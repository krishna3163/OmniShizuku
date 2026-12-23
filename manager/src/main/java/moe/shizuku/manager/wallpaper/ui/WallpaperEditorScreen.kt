package moe.shizuku.manager.wallpaper.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.compose.BouncyActionPill
import moe.shizuku.manager.ui.compose.BouncyAssistChip
import moe.shizuku.manager.ui.compose.BouncyFilledTonalIconButton
import moe.shizuku.manager.ui.compose.BouncyFilterChip
import moe.shizuku.manager.wallpaper.engine.WallpaperApplyManager
import moe.shizuku.manager.wallpaper.engine.WallpaperImageProcessor
import moe.shizuku.manager.wallpaper.model.WallpaperEditorState
import moe.shizuku.manager.wallpaper.model.WallpaperItem
import moe.shizuku.manager.wallpaper.model.WallpaperTargetScreen
import java.io.File

private enum class EditorTool(val label: String) {
    TRANSFORM("Transform"),
    BRIGHTNESS("Brightness"),
    CONTRAST("Contrast"),
    SATURATION("Saturation"),
    HUE("Hue"),
    BLUR("Blur"),
    SHARPNESS("Sharpness"),
    VIGNETTE("Vignette"),
    FILTERS("Presets & Tint")
}

@Composable
fun WallpaperEditorScreen(
    wallpaper: WallpaperItem,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember(wallpaper.id) { mutableStateOf<Bitmap?>(null) }
    var editedBitmap by remember(wallpaper.id) { mutableStateOf<Bitmap?>(null) }
    var editorState by remember(wallpaper.id) { mutableStateOf(WallpaperEditorState()) }
    var activeTool by remember { mutableStateOf(EditorTool.BRIGHTNESS) }
    var showOriginal by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(wallpaper.id) {
        val local = wallpaper.localPath?.let { File(it) }?.takeIf { it.exists() }
        val loaded = if (local != null) {
            WallpaperImageProcessor.decodeSampledBitmap(local, maxDimension = 1600)
        } else {
            withContext(Dispatchers.IO) {
                val loader = ImageLoader(context)
                val req = ImageRequest.Builder(context)
                    .data(wallpaper.imgSrc)
                    .allowHardware(false)
                    .size(1600)
                    .build()
                val res = loader.execute(req)
                (res as? SuccessResult)?.drawable?.let { (it as? BitmapDrawable)?.bitmap }
                    ?: WallpaperImageProcessor.decodeSampledBitmap(File(wallpaper.imgSrc), maxDimension = 1600)
            }
        }
        sourceBitmap = loaded
        editedBitmap = loaded
    }

    LaunchedEffect(sourceBitmap, editorState) {
        val src = sourceBitmap ?: return@LaunchedEffect
        if (!editorState.isModified) {
            editedBitmap = src
            return@LaunchedEffect
        }
        isProcessing = true
        editedBitmap = WallpaperImageProcessor.applyEditor(src, editorState)
        isProcessing = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BouncyFilledTonalIconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("Wallpaper Editor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BouncyFilledTonalIconButton(
                    onClick = { editorState = WallpaperEditorState() }
                ) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = "Reset")
                }
                BouncyFilledTonalIconButton(
                    onClick = {
                        val bmp = editedBitmap ?: return@BouncyFilledTonalIconButton
                        scope.launch {
                            WallpaperImageProcessor.saveBitmapToGallery(
                                context,
                                bmp,
                                "OmniShizuku_${wallpaper.title}_${System.currentTimeMillis()}"
                            ).onSuccess {
                                statusMessage = "Saved edited wallpaper to Pictures/OmniShizukuWallpapers"
                            }.onFailure {
                                statusMessage = "Save failed: ${it.message}"
                            }
                        }
                    }
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = "Save")
                }
            }
        }

        // Preview canvas with press-and-hold Before/After compare
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            showOriginal = true
                            tryAwaitRelease()
                            showOriginal = false
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val displayBmp = if (showOriginal) sourceBitmap else editedBitmap
            if (displayBmp != null) {
                val imageBitmap = remember(displayBmp) { displayBmp.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Edited preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                CircularProgressIndicator()
            }

            if (isProcessing) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp))
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp),
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.65f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Outlined.Compare, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (showOriginal) "Original" else "Hold to Compare",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }

        statusMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // Active tool controls
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (activeTool) {
                    EditorTool.TRANSFORM -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BouncyAssistChip(
                                onClick = { editorState = editorState.copy(rotationDegrees = (editorState.rotationDegrees + 90) % 360) },
                                label = { Text("Rotate 90°") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null) }
                            )
                            BouncyFilterChip(
                                selected = editorState.flipHorizontal,
                                onClick = { editorState = editorState.copy(flipHorizontal = !editorState.flipHorizontal) },
                                label = { Text("Flip H") },
                                leadingIcon = { Icon(Icons.Outlined.Flip, contentDescription = null) }
                            )
                            BouncyFilterChip(
                                selected = editorState.flipVertical,
                                onClick = { editorState = editorState.copy(flipVertical = !editorState.flipVertical) },
                                label = { Text("Flip V") }
                            )
                        }
                    }
                    EditorTool.BRIGHTNESS -> EditorSliderRow("Brightness", editorState.brightness, -0.6f..0.6f) {
                        editorState = editorState.copy(brightness = it)
                    }
                    EditorTool.CONTRAST -> EditorSliderRow("Contrast", editorState.contrast, 0.5f..1.8f) {
                        editorState = editorState.copy(contrast = it)
                    }
                    EditorTool.SATURATION -> EditorSliderRow("Saturation", editorState.saturation, 0f..2f) {
                        editorState = editorState.copy(saturation = it)
                    }
                    EditorTool.HUE -> EditorSliderRow("Hue", editorState.hue, -180f..180f) {
                        editorState = editorState.copy(hue = it)
                    }
                    EditorTool.BLUR -> EditorSliderRow("Blur Radius", editorState.blurRadius, 0f..25f) {
                        editorState = editorState.copy(blurRadius = it)
                    }
                    EditorTool.SHARPNESS -> EditorSliderRow("Sharpness", editorState.sharpness, 0f..1f) {
                        editorState = editorState.copy(sharpness = it)
                    }
                    EditorTool.VIGNETTE -> EditorSliderRow("Vignette", editorState.vignette, 0f..1f) {
                        editorState = editorState.copy(vignette = it)
                    }
                    EditorTool.FILTERS -> {
                        val themeTintArgb = MaterialTheme.colorScheme.primary.toArgb()
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BouncyFilterChip(
                                selected = editorState.grayscale,
                                onClick = { editorState = editorState.copy(grayscale = !editorState.grayscale) },
                                label = { Text("Grayscale") }
                            )
                            BouncyFilterChip(
                                selected = editorState.sepia,
                                onClick = { editorState = editorState.copy(sepia = !editorState.sepia) },
                                label = { Text("Sepia") }
                            )
                            BouncyFilterChip(
                                selected = editorState.overlayColorArgb != null,
                                onClick = {
                                    editorState = if (editorState.overlayColorArgb == null) {
                                        editorState.copy(
                                            overlayColorArgb = themeTintArgb,
                                            overlayAlpha = 0.25f
                                        )
                                    } else {
                                        editorState.copy(overlayColorArgb = null, overlayAlpha = 0f)
                                    }
                                },
                                label = { Text("Theme Tint") }
                            )
                        }
                    }
                }
            }
        }

        // Tool selector pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EditorTool.entries.forEach { tool ->
                BouncyFilterChip(
                    selected = activeTool == tool,
                    onClick = { activeTool = tool },
                    label = { Text(tool.label) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Apply edited button
        BouncyActionPill(
            onClick = {
                val bmp = editedBitmap ?: return@BouncyActionPill
                scope.launch {
                    WallpaperApplyManager.applyBitmap(context, bmp, WallpaperTargetScreen.BOTH)
                        .onSuccess { statusMessage = it }
                        .onFailure { statusMessage = "Apply failed: ${it.message}" }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Icon(Icons.Outlined.Wallpaper, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Apply Edited Wallpaper")
        }
    }
}

@Composable
private fun EditorSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(String.format("%.2f", value), style = MaterialTheme.typography.labelMedium)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
