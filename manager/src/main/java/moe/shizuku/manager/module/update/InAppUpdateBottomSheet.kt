@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package moe.shizuku.manager.module.update

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import moe.shizuku.manager.R

/**
 * Discrete visual states rendered by [InAppUpdateBottomSheet].
 */
sealed interface InAppUpdateState {
    data object Available : InAppUpdateState

    /**
     * Active download state. Pass a negative [progress] for indeterminate wavy progress,
     * or `0f..1f` for determinate wavy progress with optional live byte/speed/ETA stats.
     */
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = -1L,
        val bytesPerSecond: Long = 0L,
        val etaSeconds: Long = -1L,
        val isInstalling: Boolean = false
    ) : InAppUpdateState

    data object ReadyToInstall : InAppUpdateState

    data class Error(val message: String) : InAppUpdateState
}

/**
 * UI state model for the In-App Update Modal Bottom Sheet.
 */
data class UpdateInfo(
    val installedVersion: String,
    val newVersion: String,
    val appName: String = "OmniShizuku",
    val isPreRelease: Boolean = false,
    val downloadSizeBytes: Long? = null,
    val changelogMarkdown: String = "",
    val downloadUrl: String = "",
    val releaseUrl: String? = null,
    val updateState: InAppUpdateState = InAppUpdateState.Available
)

/**
 * Theme-driven color tokens for [InAppUpdateBottomSheet].
 *
 * Defaults come straight from [MaterialTheme.colorScheme] via [defaultInAppUpdateSheetColors]
 * so the sheet automatically adapts to Material You dynamic color, light/dark mode, and any
 * user-selected theme accent.
 */
data class InAppUpdateSheetColors(
    val sheetTop: Color,
    val sheetBottom: Color,
    val scrim: Color,
    val dragHandle: Color,
    val iconContainer: Color,
    val cardSurface: Color,
    val changelogSurface: Color,
    val divider: Color,
    val titleText: Color,
    val sectionLabel: Color,
    val mutedText: Color,
    val installedVersionText: Color,
    val sizeText: Color,
    val bodyText: Color,
    val newVersionText: Color,
    val accent: Color,
    val accentTextLabel: Color,
    val linkAccent: Color,
    val onAccent: Color,
    val secondaryOutline: Color,
    val preReleaseBadgeBg: Color,
    val preReleaseBadgeText: Color,
    val stableBadgeBg: Color,
    val stableBadgeText: Color,
    val errorText: Color
)

@Composable
fun defaultInAppUpdateSheetColors(): InAppUpdateSheetColors {
    val cs = MaterialTheme.colorScheme
    return InAppUpdateSheetColors(
        sheetTop = cs.surfaceContainerHigh,
        sheetBottom = cs.surfaceContainerLowest,
        scrim = cs.scrim.copy(alpha = 0.6f),
        dragHandle = cs.onSurfaceVariant.copy(alpha = 0.7f),
        iconContainer = cs.surfaceContainerHighest,
        cardSurface = cs.surfaceContainer,
        changelogSurface = cs.surfaceContainerLowest,
        divider = cs.outlineVariant.copy(alpha = 0.4f),
        titleText = cs.onSurface,
        sectionLabel = cs.onSurfaceVariant,
        mutedText = cs.onSurfaceVariant,
        installedVersionText = cs.onSurface,
        sizeText = cs.onSurfaceVariant,
        bodyText = cs.onSurface,
        newVersionText = cs.onSurface,
        accent = cs.primary,
        accentTextLabel = cs.primary,
        linkAccent = cs.primary,
        onAccent = cs.onPrimary,
        secondaryOutline = cs.outline,
        preReleaseBadgeBg = cs.tertiaryContainer,
        preReleaseBadgeText = cs.onTertiaryContainer,
        stableBadgeBg = cs.primaryContainer,
        stableBadgeText = cs.onPrimaryContainer,
        errorText = cs.error
    )
}

/**
 * Polished Material 3 edge-to-edge Modal Bottom Sheet for in-app updates.
 * Automatically switches to a compact wavy-progress sheet while downloading, and adapts
 * all colors dynamically to [MaterialTheme.colorScheme].
 */
@Composable
fun InAppUpdateBottomSheet(
    updateInfo: UpdateInfo,
    onUpdateClick: () -> Unit,
    onInstallClick: () -> Unit,
    onRetryClick: () -> Unit,
    onIgnoreClick: () -> Unit,
    onLaterClick: () -> Unit,
    onCancelDownloadClick: () -> Unit = onLaterClick,
    onDismissRequest: () -> Unit = onLaterClick,
    onLinkClick: ((String) -> Unit)? = null,
    showStableBadge: Boolean = false,
    repoBaseUrl: String? = DEFAULT_REPO_BASE_URL,
    colors: InAppUpdateSheetColors = defaultInAppUpdateSheetColors()
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val uriHandler = LocalUriHandler.current
    val downloadingState = updateInfo.updateState as? InAppUpdateState.Downloading

    val openUrl: (String) -> Unit = remember(onLinkClick, uriHandler) {
        { rawUrl ->
            if (isSafeExternalUrl(rawUrl)) {
                if (onLinkClick != null) {
                    onLinkClick(rawUrl)
                } else {
                    runCatching { uriHandler.openUri(rawUrl) }
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (downloadingState == null) onDismissRequest()
        },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        containerColor = colors.sheetTop,
        scrimColor = colors.scrim,
        dragHandle = null
    ) {
        if (downloadingState != null) {
            CompactDownloadingSheetContent(
                appName = updateInfo.appName,
                newVersion = updateInfo.newVersion,
                state = downloadingState,
                colors = colors,
                onCancelClick = onCancelDownloadClick
            )
            return@ModalBottomSheet
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(colors.sheetTop, colors.sheetBottom)
                    )
                )
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            // Centered pill drag handle (36dp x 4dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.dragHandle)
                )
            }

            // Header: App icon + Title + Release channel pill badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.iconContainer,
                    modifier = Modifier.size(60.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_hd),
                        contentDescription = "App icon",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Update available",
                        fontSize = 23.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.titleText,
                        lineHeight = 28.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (updateInfo.isPreRelease || showStableBadge) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val badgeBg = if (updateInfo.isPreRelease) {
                            colors.preReleaseBadgeBg
                        } else {
                            colors.stableBadgeBg
                        }
                        val badgeTextColor = if (updateInfo.isPreRelease) {
                            colors.preReleaseBadgeText
                        } else {
                            colors.stableBadgeText
                        }
                        val badgeLabel = if (updateInfo.isPreRelease) "Pre-release" else "Stable"
                        Surface(
                            shape = CircleShape,
                            color = badgeBg
                        ) {
                            Text(
                                text = badgeLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = badgeTextColor,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Version comparison & download size card
            VersionComparisonCard(
                installedVersion = updateInfo.installedVersion,
                newVersion = updateInfo.newVersion,
                downloadSizeBytes = updateInfo.downloadSizeBytes,
                colors = colors
            )

            // Changelog ("What's new") section
            if (updateInfo.changelogMarkdown.isNotBlank()) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "What's new",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.sectionLabel
                )
                Spacer(modifier = Modifier.height(8.dp))

                val changelogText = remember(
                    updateInfo.changelogMarkdown,
                    repoBaseUrl,
                    colors.linkAccent,
                    colors.newVersionText,
                    colors.bodyText,
                    openUrl
                ) {
                    parseChangelogMarkdown(
                        markdown = updateInfo.changelogMarkdown,
                        repoBaseUrl = repoBaseUrl,
                        accentColor = colors.linkAccent,
                        headingColor = colors.newVersionText,
                        bodyColor = colors.bodyText,
                        onLinkClick = openUrl
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.changelogSurface,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                    ) {
                        Text(
                            text = changelogText,
                            style = TextStyle(
                                fontSize = 14.sp,
                                lineHeight = 21.sp,
                                color = colors.bodyText
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Optional inline error message above primary button
            if (updateInfo.updateState is InAppUpdateState.Error) {
                Text(
                    text = updateInfo.updateState.message,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.errorText,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }

            // Primary pinned capsule button
            PrimaryUpdateButton(
                state = updateInfo.updateState,
                colors = colors,
                onUpdateClick = onUpdateClick,
                onInstallClick = onInstallClick,
                onRetryClick = onRetryClick
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Secondary outlined pill buttons row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onIgnoreClick,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, colors.secondaryOutline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.Transparent,
                        contentColor = colors.accent
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(
                        text = "Ignore",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onLaterClick,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, colors.secondaryOutline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.Transparent,
                        contentColor = colors.accent
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(
                        text = "Later",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/**
 * Compact downloading sheet matching Material 3 Expressive wavy ("snake") progress design.
 */
@Composable
private fun CompactDownloadingSheetContent(
    appName: String,
    newVersion: String,
    state: InAppUpdateState.Downloading,
    colors: InAppUpdateSheetColors,
    onCancelClick: () -> Unit
) {
    val versionLabel = remember(newVersion) { normalizeVersionLabel(newVersion) }
    val clamped = if (state.progress >= 0f) state.progress.coerceIn(0f, 1f) else -1f
    val pct = if (clamped >= 0f) (clamped * 100f).toInt() else -1
    val sizeSummary = remember(state.downloadedBytes, state.totalBytes) {
        formatDownloadedOfTotal(state.downloadedBytes, state.totalBytes)
    }
    val speedEtaLine = remember(state.bytesPerSecond, state.etaSeconds, state.isInstalling) {
        if (state.isInstalling) {
            "Preparing installer…"
        } else {
            formatSpeedAndEta(state.bytesPerSecond, state.etaSeconds)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(colors.sheetTop, colors.sheetBottom)
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp, bottom = 16.dp)
    ) {
        Text(
            text = if (state.isInstalling) "Installing update..." else "Downloading update...",
            fontSize = 23.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.titleText,
            lineHeight = 28.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "$appName $versionLabel",
            fontSize = 14.sp,
            color = colors.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(20.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.cardSurface,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {
                    contentDescription = when {
                        state.isInstalling -> "Installing update"
                        pct >= 0 -> "Downloading update, $pct percent complete"
                        else -> "Downloading update"
                    }
                    liveRegion = LiveRegionMode.Polite
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = sizeSummary ?: if (state.isInstalling) "Finalizing…" else "Preparing…",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.titleText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (pct >= 0) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "$pct%",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.accent
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (clamped >= 0f && !state.isInstalling) {
                    LinearWavyProgressIndicator(
                        progress = { clamped },
                        color = colors.accent,
                        trackColor = colors.accent.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearWavyProgressIndicator(
                        color = colors.accent,
                        trackColor = colors.accent.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (speedEtaLine != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = speedEtaLine,
                        fontSize = 14.sp,
                        color = colors.sizeText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        OutlinedButton(
            onClick = onCancelClick,
            enabled = !state.isInstalling,
            shape = CircleShape,
            border = BorderStroke(
                width = 1.dp,
                color = if (state.isInstalling) {
                    colors.secondaryOutline.copy(alpha = 0.35f)
                } else {
                    colors.secondaryOutline
                }
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.Transparent,
                contentColor = colors.accent,
                disabledContentColor = colors.accent.copy(alpha = 0.4f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(
                text = "Cancel",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun VersionComparisonCard(
    installedVersion: String,
    newVersion: String,
    downloadSizeBytes: Long?,
    colors: InAppUpdateSheetColors
) {
    val formattedSize = remember(downloadSizeBytes) { formatDownloadSize(downloadSizeBytes) }
    val installedLabel = remember(installedVersion) { normalizeVersionLabel(installedVersion) }
    val newLabel = remember(newVersion) { normalizeVersionLabel(newVersion) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.cardSurface,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 15.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Updating from $installedLabel to $newLabel"
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Installed",
                        fontSize = 12.sp,
                        color = colors.mutedText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = installedLabel,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.installedVersionText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.mutedText,
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(20.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "New",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.accentTextLabel,
                        textAlign = TextAlign.End
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = newLabel,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.newVersionText,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (formattedSize != null) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = colors.divider
                )
                Text(
                    text = "Download size: $formattedSize",
                    fontSize = 14.sp,
                    color = colors.sizeText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)
                )
            }
        }
    }
}

@Composable
private fun PrimaryUpdateButton(
    state: InAppUpdateState,
    colors: InAppUpdateSheetColors,
    onUpdateClick: () -> Unit,
    onInstallClick: () -> Unit,
    onRetryClick: () -> Unit
) {
    val label = when (state) {
        is InAppUpdateState.Available -> "Update"
        is InAppUpdateState.ReadyToInstall -> "Install"
        is InAppUpdateState.Error -> "Retry"
        is InAppUpdateState.Downloading -> "Downloading…"
    }
    val onClick = when (state) {
        is InAppUpdateState.Available -> onUpdateClick
        is InAppUpdateState.ReadyToInstall -> onInstallClick
        is InAppUpdateState.Error -> onRetryClick
        is InAppUpdateState.Downloading -> ({})
    }
    Button(
        onClick = onClick,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accent,
            contentColor = colors.onAccent
        ),
        contentPadding = PaddingValues(horizontal = 24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        Text(
            text = label,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal const val DEFAULT_REPO_BASE_URL = "https://github.com/krishna3163/OmniShizuku"

internal fun normalizeVersionLabel(version: String): String {
    val trimmed = version.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.startsWith("v", ignoreCase = true) || trimmed.startsWith("r", ignoreCase = true)) {
        trimmed
    } else {
        "v$trimmed"
    }
}

internal fun formatDownloadSize(bytes: Long?): String? {
    if (bytes == null || bytes <= 0L) return null
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.1f GB", bytes / gb)
        bytes >= mb -> {
            val value = bytes / mb
            if (value >= 10.0) {
                String.format(Locale.US, "%.0f MB", value)
            } else {
                String.format(Locale.US, "%.1f MB", value)
            }
        }
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

internal fun formatDownloadedOfTotal(downloadedBytes: Long, totalBytes: Long): String? {
    if (downloadedBytes <= 0L && totalBytes <= 0L) return null
    val readLabel = formatDownloadSize(downloadedBytes.coerceAtLeast(0L)) ?: "0 B"
    val totalLabel = formatDownloadSize(totalBytes)
    return if (totalLabel != null) {
        "$readLabel of $totalLabel"
    } else {
        readLabel
    }
}

internal fun formatDownloadSpeed(bytesPerSecond: Long): String? {
    if (bytesPerSecond <= 0L) return null
    val size = formatDownloadSize(bytesPerSecond) ?: return null
    return "$size/s"
}

internal fun formatEta(etaSeconds: Long): String? {
    if (etaSeconds < 0L) return null
    return when {
        etaSeconds < 60L -> {
            val unit = if (etaSeconds == 1L) "second" else "seconds"
            "$etaSeconds $unit left"
        }
        etaSeconds < 3600L -> {
            val mins = etaSeconds / 60L
            val unit = if (mins == 1L) "minute" else "minutes"
            "$mins $unit left"
        }
        else -> {
            val hours = etaSeconds / 3600L
            val unit = if (hours == 1L) "hour" else "hours"
            "$hours $unit left"
        }
    }
}

internal fun formatSpeedAndEta(bytesPerSecond: Long, etaSeconds: Long): String? {
    val parts = listOfNotNull(
        formatDownloadSpeed(bytesPerSecond),
        formatEta(etaSeconds)
    )
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

internal fun isSafeExternalUrl(url: String): Boolean {
    val trimmed = url.trim().lowercase(Locale.US)
    return trimmed.startsWith("https://") || trimmed.startsWith("http://")
}

private val MARKDOWN_HEADING_REGEX = Regex("^(#{1,6})\\s+(.*)$")
private val MARKDOWN_BULLET_REGEX = Regex("^[-*•]\\s+(.*)$")
private val INLINE_TOKEN_REGEX = Regex(
    """(\*\*[^*]+\*\*)|(\[[^\]]+]\(https?://[^\s)]+\))|(https?://[^\s)]+)|(#\d+)|(\b[vV]?\d+\.\d+[^\s]*\.\.\.[vV]?\d+\.\d+[^\s]*\b)"""
)

/**
 * Lightweight, zero-dependency GitHub-style Markdown parser returning an [AnnotatedString]
 * with bold headings, bullet items, bold metadata labels, and clickable underlined links.
 */
internal fun parseChangelogMarkdown(
    markdown: String,
    repoBaseUrl: String? = DEFAULT_REPO_BASE_URL,
    accentColor: Color = Color(0xFF4CE600),
    headingColor: Color = Color.White,
    bodyColor: Color = Color(0xFFE0E4DF),
    onLinkClick: ((String) -> Unit)? = null
): AnnotatedString {
    val lines = markdown.replace("\r\n", "\n").replace("\r", "\n").lines()
    val cleanBase = repoBaseUrl?.trimEnd('/')?.takeIf { isSafeExternalUrl(it) }
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = accentColor,
            textDecoration = TextDecoration.Underline,
            fontWeight = FontWeight.Medium
        )
    )

    return buildAnnotatedString {
        lines.forEachIndexed { index, rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                if (index < lines.lastIndex) append("\n")
                return@forEachIndexed
            }

            val headingMatch = MARKDOWN_HEADING_REGEX.matchEntire(trimmed)
            val bulletMatch = MARKDOWN_BULLET_REGEX.matchEntire(trimmed)

            when {
                headingMatch != null -> {
                    val headingText = headingMatch.groupValues[2].trim()
                    pushStyle(
                        SpanStyle(
                            color = headingColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    append(headingText)
                    pop()
                }
                bulletMatch != null -> {
                    pushStyle(SpanStyle(color = bodyColor))
                    append("• ")
                    appendInlineMarkdown(
                        text = bulletMatch.groupValues[1],
                        repoBaseUrl = cleanBase,
                        headingColor = headingColor,
                        linkStyles = linkStyles,
                        onLinkClick = onLinkClick
                    )
                    pop()
                }
                else -> {
                    pushStyle(SpanStyle(color = bodyColor))
                    appendInlineMarkdown(
                        text = trimmed,
                        repoBaseUrl = cleanBase,
                        headingColor = headingColor,
                        linkStyles = linkStyles,
                        onLinkClick = onLinkClick
                    )
                    pop()
                }
            }

            if (index < lines.lastIndex) append("\n")
        }
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(
    text: String,
    repoBaseUrl: String?,
    headingColor: Color,
    linkStyles: TextLinkStyles,
    onLinkClick: ((String) -> Unit)?
) {
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("**") && token.endsWith("**") && token.length > 4 -> {
                pushStyle(SpanStyle(color = headingColor, fontWeight = FontWeight.Bold))
                append(token.substring(2, token.length - 2))
                pop()
            }
            token.startsWith("[") && token.contains("](") && token.endsWith(")") -> {
                val closeBracket = token.indexOf("](")
                val label = token.substring(1, closeBracket)
                val url = token.substring(closeBracket + 2, token.length - 1)
                appendSafeLink(label = label, url = url, linkStyles = linkStyles, onLinkClick = onLinkClick)
            }
            token.startsWith("https://") || token.startsWith("http://") -> {
                appendSafeLink(label = token, url = token, linkStyles = linkStyles, onLinkClick = onLinkClick)
            }
            token.startsWith("#") && token.length > 1 && token.substring(1).all { it.isDigit() } -> {
                if (repoBaseUrl != null) {
                    val url = "$repoBaseUrl/pull/${token.substring(1)}"
                    appendSafeLink(label = token, url = url, linkStyles = linkStyles, onLinkClick = onLinkClick)
                } else {
                    append(token)
                }
            }
            token.contains("...") -> {
                if (repoBaseUrl != null) {
                    val url = "$repoBaseUrl/compare/$token"
                    appendSafeLink(label = token, url = url, linkStyles = linkStyles, onLinkClick = onLinkClick)
                } else {
                    append(token)
                }
            }
            else -> append(token)
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

private fun AnnotatedString.Builder.appendSafeLink(
    label: String,
    url: String,
    linkStyles: TextLinkStyles,
    onLinkClick: ((String) -> Unit)?
) {
    if (!isSafeExternalUrl(url)) {
        append(label)
        return
    }
    pushLink(
        LinkAnnotation.Url(
            url = url,
            styles = linkStyles,
            linkInteractionListener = if (onLinkClick != null) {
                { onLinkClick(url) }
            } else {
                null
            }
        )
    )
    append(label)
    pop()
}
