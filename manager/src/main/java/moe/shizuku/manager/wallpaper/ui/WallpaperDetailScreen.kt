package moe.shizuku.manager.wallpaper.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.launch
import moe.shizuku.manager.ui.compose.BouncyActionPill
import moe.shizuku.manager.ui.compose.BouncyAssistChip
import moe.shizuku.manager.ui.compose.BouncyFilledTonalIconButton
import moe.shizuku.manager.ui.compose.BouncyFilterChip
import moe.shizuku.manager.wallpaper.engine.WallpaperApplyManager
import moe.shizuku.manager.wallpaper.engine.WallpaperImageProcessor
import moe.shizuku.manager.wallpaper.model.WallpaperCollection
import moe.shizuku.manager.wallpaper.model.WallpaperFitMode
import moe.shizuku.manager.wallpaper.model.WallpaperItem
import moe.shizuku.manager.wallpaper.model.WallpaperPalette
import moe.shizuku.manager.wallpaper.model.WallpaperQuality
import moe.shizuku.manager.wallpaper.model.WallpaperTargetScreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class PreviewOverlayMode(val label: String) {
    NONE("Clean"),
    HOME("Home"),
    LOCK("Lock")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WallpaperDetailScreen(
    items: List<WallpaperItem>,
    initialIndex: Int,
    collections: List<WallpaperCollection>,
    onBack: () -> Unit,
    onToggleFavorite: (WallpaperItem) -> Unit,
    onMarkViewed: (WallpaperItem) -> Unit,
    onApply: (WallpaperItem, WallpaperTargetScreen, WallpaperFitMode) -> Unit,
    onRestorePrevious: (WallpaperTargetScreen) -> Unit,
    onDownload: (WallpaperItem, WallpaperQuality) -> Unit,
    onAddToCollection: (Long, WallpaperItem) -> Unit,
    onOpenEditor: (WallpaperItem) -> Unit,
    onShare: (WallpaperItem) -> Unit
) {
    if (items.isEmpty()) {
        onBack()
        return
    }
    val safeInitial = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { items.size })
    val currentItem = items[pagerState.currentPage]
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var fitMode by remember { mutableStateOf(WallpaperFitMode.FILL) }
    var overlayMode by remember { mutableStateOf(PreviewOverlayMode.NONE) }
    var showApplySheet by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var extractedPalette by remember(currentItem.id) { mutableStateOf<WallpaperPalette?>(null) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentItem.id) {
        onMarkViewed(currentItem)
        runCatching {
            val loader = ImageLoader(context)
            val req = ImageRequest.Builder(context)
                .data(currentItem.previewUrl)
                .allowHardware(false)
                .size(256)
                .build()
            val res = loader.execute(req)
            if (res is SuccessResult) {
                val bmp = (res.drawable as? BitmapDrawable)?.bitmap
                if (bmp != null) {
                    extractedPalette = WallpaperImageProcessor.extractPalette(bmp)
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val pageItem = items.getOrNull(page) ?: return@HorizontalPager
            var scale by remember(pageItem.id) { mutableFloatStateOf(1f) }
            var offset by remember(pageItem.id) { mutableStateOf(Offset.Zero) }
            val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                scale = nextScale
                offset = if (nextScale > 1.01f) offset + panChange else Offset.Zero
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .transformable(state = transformState)
            ) {
                AsyncImage(
                    model = pageItem.localPath ?: pageItem.imgSrc,
                    contentDescription = pageItem.title,
                    contentScale = if (fitMode == WallpaperFitMode.FIT) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
            }
        }

        // Simulated Home / Lock screen overlays
        when (overlayMode) {
            PreviewOverlayMode.LOCK -> LockScreenOverlayPreview()
            PreviewOverlayMode.HOME -> HomeScreenOverlayPreview()
            PreviewOverlayMode.NONE -> Unit
        }

        // Top controls bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BouncyFilledTonalIconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PreviewOverlayMode.entries.forEach { mode ->
                    BouncyFilterChip(
                        selected = overlayMode == mode,
                        onClick = { overlayMode = mode },
                        label = { Text(mode.label, maxLines = 1) }
                    )
                }
            }

            BouncyFilterChip(
                selected = fitMode == WallpaperFitMode.SCROLLABLE,
                onClick = {
                    val next = when (fitMode) {
                        WallpaperFitMode.FILL -> WallpaperFitMode.FIT
                        WallpaperFitMode.FIT -> WallpaperFitMode.SCROLLABLE
                        WallpaperFitMode.SCROLLABLE -> WallpaperFitMode.FILL
                    }
                    fitMode = next
                },
                label = { Text(fitMode.label, maxLines = 1) },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.AspectRatio,
                        contentDescription = "Cycle Fit/Fill/Scrollable",
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }

        // Bottom metadata + actions dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                    )
                )
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentItem.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            currentItem.sourceName,
                            currentItem.resolution,
                            currentItem.author?.let { "by $it" }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Dominant palette swatches
                extractedPalette?.let { pal ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOfNotNull(pal.dominant, pal.vibrant, pal.muted).take(3).forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(c)
                            )
                        }
                    }
                }
            }

            actionFeedback?.let { msg ->
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Secondary pill actions row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BouncyAssistChip(
                    onClick = { onToggleFavorite(currentItem) },
                    label = { Text(if (currentItem.isFavorite) "Saved" else "Favorite") },
                    leadingIcon = {
                        Icon(
                            if (currentItem.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = if (currentItem.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                    }
                )
                BouncyAssistChip(
                    onClick = { showDownloadSheet = true },
                    label = { Text("Download") },
                    leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) }
                )
                BouncyAssistChip(
                    onClick = { onOpenEditor(currentItem) },
                    label = { Text("Edit") },
                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) }
                )
                BouncyAssistChip(
                    onClick = { showCollectionDialog = true },
                    label = { Text("Collect") },
                    leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, contentDescription = null) }
                )
                BouncyAssistChip(
                    onClick = { onShare(currentItem) },
                    label = { Text("Share") },
                    leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) }
                )
                BouncyAssistChip(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Wallpaper URL", currentItem.imgSrc))
                        actionFeedback = "Copied wallpaper URL"
                    },
                    label = { Text("Copy URL") },
                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) }
                )
                BouncyAssistChip(
                    onClick = { showInfoSheet = true },
                    label = { Text("Info") },
                    leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) }
                )
                BouncyAssistChip(
                    onClick = { showReportDialog = true },
                    label = { Text("Report") },
                    leadingIcon = { Icon(Icons.Outlined.Flag, contentDescription = null) }
                )
            }

            // Primary Apply pill
            BouncyActionPill(
                onClick = { showApplySheet = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Wallpaper, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Apply Wallpaper (${fitMode.label})")
            }
        }
    }

    if (showApplySheet) {
        ModalBottomSheet(onDismissRequest = { showApplySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Apply Wallpaper", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "Choose target screen (${fitMode.label} mode)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                WallpaperTargetScreen.entries.forEach { target ->
                    val icon = when (target) {
                        WallpaperTargetScreen.HOME -> Icons.Rounded.Home
                        WallpaperTargetScreen.LOCK -> Icons.Outlined.Lock
                        WallpaperTargetScreen.BOTH -> Icons.Rounded.PhoneAndroid
                    }
                    BouncyActionPill(
                        onClick = {
                            showApplySheet = false
                            onApply(currentItem, target, fitMode)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(icon, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(target.label)
                    }
                }
                if (WallpaperApplyManager.hasPreviousBackup(context)) {
                    BouncyAssistChip(
                        onClick = {
                            showApplySheet = false
                            onRestorePrevious(WallpaperTargetScreen.BOTH)
                        },
                        label = { Text("Restore Previous Wallpaper") },
                        leadingIcon = { Icon(Icons.Outlined.Restore, contentDescription = null) }
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showDownloadSheet) {
        ModalBottomSheet(onDismissRequest = { showDownloadSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Download Quality", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                WallpaperQuality.entries.forEach { quality ->
                    BouncyActionPill(
                        onClick = {
                            showDownloadSheet = false
                            onDownload(currentItem, quality)
                            actionFeedback = "Queued ${quality.label} download"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(quality.label)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showInfoSheet) {
        ModalBottomSheet(onDismissRequest = { showInfoSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Wallpaper Details", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                InfoRow("Title", currentItem.title)
                InfoRow("Source", currentItem.sourceName)
                InfoRow("Author", currentItem.author ?: "Unknown")
                InfoRow("Resolution", currentItem.resolution ?: "Auto")
                InfoRow("Aspect Ratio", currentItem.aspectRatioLabel)
                InfoRow("Orientation", currentItem.orientation.name)
                InfoRow("Format", currentItem.inferredFormat)
                InfoRow("Category", currentItem.category ?: "General")
                currentItem.fileSize?.let { bytes ->
                    InfoRow("File Size", String.format("%.2f MB", bytes / (1024f * 1024f)))
                }
                currentItem.creationDate?.let { InfoRow("Date", it) }
                currentItem.description?.let { InfoRow("Description", it) }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showCollectionDialog) {
        AlertDialog(
            onDismissRequest = { showCollectionDialog = false },
            title = { Text("Add to Collection") },
            text = {
                if (collections.isEmpty()) {
                    Text("No custom collections yet. Create one in the Library tab.")
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        collections.forEach { col ->
                            val alreadyIn = currentItem.id in col.itemIds
                            BouncyFilterChip(
                                selected = alreadyIn,
                                onClick = {
                                    onAddToCollection(col.id, currentItem)
                                    showCollectionDialog = false
                                },
                                label = { Text(col.name) },
                                leadingIcon = if (alreadyIn) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null) }
                                } else null
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCollectionDialog = false }) { Text("Close") }
            }
        )
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report or Attribution") },
            text = {
                Text(
                    "Wallpapers are fetched directly from ${currentItem.sourceName} (${currentItem.url ?: currentItem.imgSrc}). " +
                        "You can open the original source page to report copyright or content issues directly to the provider."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showReportDialog = false
                    val url = currentItem.url ?: currentItem.imgSrc
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                    }
                }) { Text("Open Source") }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LockScreenOverlayPreview() {
    val timeText = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }
    val dateText = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date()) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Outlined.Lock, contentDescription = null, tint = Color.White.copy(alpha = 0.9f))
        Spacer(Modifier.height(8.dp))
        Text(
            text = timeText,
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Light,
            color = Color.White
        )
        Text(
            text = dateText,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White.copy(alpha = 0.88f)
        )
    }
}

@Composable
private fun HomeScreenOverlayPreview() {
    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 176.dp, start = 24.dp, end = 24.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            repeat(4) {
                Surface(
                    modifier = Modifier.size(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.25f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Apps, contentDescription = null, tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
