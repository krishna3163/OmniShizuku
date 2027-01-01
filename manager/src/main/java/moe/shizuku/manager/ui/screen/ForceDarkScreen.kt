package moe.shizuku.manager.ui.screen

import android.content.pm.PackageInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.component.televisionTextInput
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxActions
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxPermissionBanner
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import moe.shizuku.manager.manage.ForceDark
import moe.shizuku.manager.manage.InstalledPackages
import moe.shizuku.manager.service.HidingWatchService
import moe.shizuku.manager.ui.component.AppFilterChip
import moe.shizuku.manager.ui.component.AppIcon
import moe.shizuku.manager.ui.component.AppRowLine
import moe.shizuku.manager.ui.component.AppStatusChips
import moe.shizuku.manager.ui.component.ScrollToTopButton
import moe.shizuku.manager.ui.component.rowKey
import moe.shizuku.manager.ui.component.CenteredMessage
import moe.shizuku.manager.ui.component.ExpressiveSwitch
import moe.shizuku.manager.ui.component.SegmentedCard
import moe.shizuku.manager.ui.component.appLabel
import moe.shizuku.manager.utils.ShizukuStateMachine

private enum class ForceDarkFilter {
    ALL,
    FORCED,
    NOT_FORCED
}

/**
 * One switch per app, over the force-dark rule.
 *
 * A list rather than a settings page, because this is a rule about apps and there are hundreds of
 * them: the same shape the hiding lists use, asking a different question. Only apps that can be
 * opened are listed, which is the whole population the question is about - an app with no launcher
 * is an app nobody sits in front of, and the switches below only matter while something is open.
 *
 * Toggling closes the app. Not tidiness: the switches are read when an app starts, so an app that
 * is already running keeps whatever it found, and without the close the feature looks broken until
 * the user works out that they have to reopen things. The app being toggled is behind this screen
 * rather than in front of it, so closing it is invisible.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForceDarkScreen(bottomPadding: Dp, onBack: () -> Unit) {
    val context = LocalContext.current
    val pm = context.packageManager

    var apps by remember { mutableStateOf<List<PackageInfo>>(emptyList()) }
    var forced by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var version by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(ShizukuStateMachine.isRunning()) }
    var gateOn by remember { mutableStateOf(ForceDark.isEnabled()) }
    var systemTheme by remember { mutableStateOf(ForceDark.usesSystemTheme()) }
    var justToggled by remember { mutableStateOf<String?>(null) }
    var confirmVisibleBatch by remember { mutableStateOf<Boolean?>(null) }
    var batchRunning by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(ForceDarkFilter.ALL) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(version) {
        loading = true
        apps = withContext(Dispatchers.IO) {
            // Only apps with something in the launcher: force dark applies to an app somebody
            // opens. Which those are is asked of the shell, for the same reason the list is.
            val all = InstalledPackages.all(context, 0)
            val launchable = InstalledPackages.launchable()
            if (launchable != null) {
                all.filter { it.packageName in launchable }
            } else {
                all.filter {
                    runCatching { pm.getLaunchIntentForPackage(it.packageName) != null }
                        .getOrDefault(false)
                }
            }
        }
        forced = withContext(Dispatchers.IO) { ForceDark.apps() }
        running = ShizukuStateMachine.isRunning()
        gateOn = ForceDark.isEnabled()
        systemTheme = ForceDark.usesSystemTheme()
        // Opening the list is as good a reason as any to make sure the watch is up: it may have
        // stood itself down while Shizuku was away, and a list that does nothing looks like a
        // broken switch.
        if (ForceDark.hasWorkToDo()) {
            withContext(Dispatchers.IO) { HidingWatchService.refresh(context) }
        }
        loading = false
    }

    /**
     * Flips one app: the list, then the close that makes the list mean something.
     *
     * The close is what the user would otherwise do by hand every single time, and the reason it
     * is here rather than in a note is that a force-dark feature that appears not to work is
     * indistinguishable from one that does not exist.
     */
    fun toggle(packageName: String, wanted: Boolean) {
        forced = if (wanted) forced + packageName else forced - packageName
        justToggled = packageName
        scope.launch {
            withContext(Dispatchers.IO) {
                ForceDark.setForced(packageName, wanted)
                if (running) {
                    // The app is closed whether it is being turned on or off: in both directions
                    // the running process is holding the old answer.
                    ForceDark.restart(packageName)
                    HidingWatchService.refresh(context)
                }
            }
        }
    }

    val shown = remember(apps, forced, query, filter) {
        val byState = when (filter) {
            ForceDarkFilter.ALL -> apps
            ForceDarkFilter.FORCED -> apps.filter { it.packageName in forced }
            ForceDarkFilter.NOT_FORCED -> apps.filter { it.packageName !in forced }
        }
        val trimmed = query.trim()
        val searched = if (trimmed.isBlank()) {
            byState
        } else {
            byState.filter {
                appLabel(pm, it).contains(trimmed, ignoreCase = true) ||
                    it.packageName.contains(trimmed, ignoreCase = true)
            }
        }
        // The forced apps first, then by name, for the same reason the hiding lists do it: what
        // somebody opens this screen for is what is already on it. The names are resolved once,
        // before the sort, for the reason the hiding list gives.
        searched
            .map { app -> app to appLabel(pm, app).lowercase() }
            .sortedWith(
                compareBy({ (app, _) -> app.packageName !in forced }, { (_, label) -> label })
            )
            .map { (app, _) -> app }
    }

    // One place for what turning the mode on or off does: the setting, the screen's own state and
    // telling the watch to look again are three things that must not drift apart, and the switch
    // that does them has moved to the header.
    fun setGate(checked: Boolean) {
        gateOn = checked
        scope.launch {
            withContext(Dispatchers.IO) {
                ForceDark.setEnabled(checked)
                // Turning it off has to put the switches back whether or not this app is the one
                // holding them: the user has just asked for exactly that.
                if (!checked) ForceDark.restoreAlways()
                HidingWatchService.refresh(context)
            }
            version++
        }
    }

    var showInfoDialog by remember { mutableStateOf(false) }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text(stringResource(R.string.force_dark_overview_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.labs_force_dark_desc))
                    Text(stringResource(R.string.force_dark_overview_summary, forced.size))
                    Text(
                        text = stringResource(R.string.force_dark_compatibility_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.force_dark_advanced_limits),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        )
    }

    var favorites by remember { mutableStateOf(ToolboxActions.loadFavorites(context)) }
    val isFav = "dark_every_app" in favorites

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxPalette.BgCanvas)
    ) {
        // Minimal newui.zip Top Bar (Back, Info, Star)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ToolboxPalette.TextPrimary)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { showInfoDialog = true }) {
                Icon(Icons.Outlined.Info, contentDescription = "Info", tint = ToolboxPalette.TextSecondary)
            }
            IconButton(onClick = { favorites = ToolboxActions.toggleFavorite(context, "dark_every_app") }) {
                Icon(
                    imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (isFav) ToolboxPalette.AmberTint else ToolboxPalette.TextSecondary,
                )
            }
        }

        // newui.zip #042 "Dark for every app" Socket Plug-In Hero + Off/On Switch + Tips
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(ToolboxPalette.SocketStripBg.copy(alpha = 0.55f)),
            ) {
                val cordColor = if (gateOn) ToolboxPalette.ActivePillBg else ToolboxPalette.TextMuted.copy(alpha = 0.65f)
                val stripColor = ToolboxPalette.SocketStripBg.copy(alpha = 0.85f)
                val holeColor = ToolboxPalette.SocketHoleDark
                val pinDotColor = ToolboxPalette.TextSecondary.copy(alpha = 0.7f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cy = size.height / 2f
                    val leftX = size.width * 0.25f
                    val rightX = size.width * 0.72f
                    val cord = Path().apply {
                        moveTo(0f, size.height)
                        cubicTo(size.width * 0.08f, size.height * 0.78f, size.width * 0.12f, cy, leftX, cy)
                    }
                    drawPath(
                        path = cord,
                        color = cordColor,
                        style = Stroke(width = 10f, cap = StrokeCap.Round),
                    )
                    drawRoundRect(
                        color = stripColor,
                        topLeft = Offset(rightX - 80f, cy - 68f),
                        size = Size(160f, 136f),
                        cornerRadius = CornerRadius(34f, 34f),
                    )
                    drawCircle(holeColor, radius = 44f, center = Offset(rightX, cy))
                    drawCircle(pinDotColor, radius = 6.5f, center = Offset(rightX - 16f, cy - 6f))
                    drawCircle(pinDotColor, radius = 6.5f, center = Offset(rightX + 16f, cy - 6f))
                    drawCircle(pinDotColor, radius = 7.5f, center = Offset(rightX, cy + 12f))
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 56.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    HexSocketBadge(
                        icon = Icons.Outlined.Contrast,
                        size = 52.dp,
                        containerColor = if (gateOn) ToolboxPalette.ActivePillBg else ToolboxPalette.SocketStripBg,
                        contentColor = if (gateOn) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
                    )
                }
            }
            Column {
                Text(
                    text = "Dark for every app",
                    color = ToolboxPalette.TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = if (!gateOn) "For apps without a dark theme" else "${forced.size} app(s) forced dark",
                    color = ToolboxPalette.TextSecondary,
                    fontSize = 12.5.sp,
                )
            }
            if (!running) {
                ToolboxPermissionBanner(
                    text = "Needs Shizuku running to force dark mode",
                    onClick = { showInfoDialog = true },
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ToolboxPalette.CardSurface)
                    .clickable { setGate(!gateOn) }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (gateOn) "On" else "Off",
                    color = ToolboxPalette.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Switch(
                    checked = gateOn,
                    onCheckedChange = { checked -> setGate(checked) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ToolboxPalette.ActivePillText,
                        checkedTrackColor = ToolboxPalette.ActivePillBg,
                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                        uncheckedTrackColor = ToolboxPalette.SocketHoleDark,
                    ),
                )
            }
            ToolboxTipRow("Close and open an app again to see it. Apps with a real dark theme are left alone.")
        }

        val allVisibleForced = shown.isNotEmpty() && shown.all { it.packageName in forced }
        TextButton(
            onClick = { confirmVisibleBatch = !allVisibleForced },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            enabled = running && gateOn && shown.isNotEmpty() && !batchRunning
        ) {
            Text(
                when {
                    batchRunning -> stringResource(R.string.force_dark_batch_applying)
                    allVisibleForced -> stringResource(R.string.force_dark_batch_clear_visible, shown.size)
                    else -> stringResource(R.string.force_dark_batch_force_visible, shown.size)
                }
            )
        }

        // The switch itself is in the header; what used to be here was a card saying "Enabled" or
        // "Disabled" above the list, which is the one thing a switch already says.

        SegmentedCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.force_dark_system_theme)) },
                supportingContent = {
                    Text(
                        text = stringResource(R.string.force_dark_system_theme_summary),
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                trailingContent = {
                    ExpressiveSwitch(
                        checked = systemTheme,
                        onCheckedChange = { checked ->
                            systemTheme = checked
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    ForceDark.setUsesSystemTheme(checked)
                                    // Off means the theme goes back now, not on the next app
                                    // change that may never come.
                                    if (!checked) ForceDark.restoreAlways()
                                    HidingWatchService.refresh(context)
                                }
                            }
                        }
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )
        }

        // A mode that is switched off keeps its list, dimmed: the list is what the gate exists to
        // preserve, and the per-app switches on it are one of the reasons to come back to a mode
        // that is off.
        val contentAlpha = if (gateOn) 1f else GateOffAlpha

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(contentAlpha)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppFilterChip(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.force_dark_filter_all),
                count = apps.size,
                selected = filter == ForceDarkFilter.ALL,
                enabled = gateOn,
                onClick = { filter = ForceDarkFilter.ALL }
            )
            AppFilterChip(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.force_dark_filter_forced),
                count = apps.count { it.packageName in forced },
                selected = filter == ForceDarkFilter.FORCED,
                enabled = gateOn,
                onClick = { filter = ForceDarkFilter.FORCED }
            )
            AppFilterChip(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.force_dark_filter_not),
                count = apps.count { it.packageName !in forced },
                selected = filter == ForceDarkFilter.NOT_FORCED,
                enabled = gateOn,
                onClick = { filter = ForceDarkFilter.NOT_FORCED }
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .alpha(contentAlpha)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .televisionTextInput(MaterialTheme.shapes.extraLarge),
            // Shut with the list while the gate is off: what is shown then is what is being kept,
            // not something to sieve.
            enabled = gateOn,
            placeholder = { Text(stringResource(R.string.app_management_search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(android.R.string.cancel)
                        )
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedBorderColor = OmniTokens.brandPrimary()
            )
        )

        Box(modifier = Modifier.fillMaxSize().alpha(contentAlpha)) {
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 4.dp,
                    end = 16.dp,
                    bottom = bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(shown, key = { it.rowKey() }) { pi ->
                    val isForced = pi.packageName in forced
                    SegmentedCard {
                        ListItem(
                            leadingContent = { AppIcon(pi) },
                            headlineContent = { Text(appLabel(pm, pi)) },
                            supportingContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    AppRowLine(
                                        text = if (justToggled == pi.packageName) {
                                            stringResource(R.string.force_dark_toggled)
                                        } else {
                                            pi.packageName
                                        }
                                    ) {
                                        AppStatusChips(pi, hidden = false)
                                        ExpressiveSwitch(
                                            checked = isForced,
                                            enabled = running && gateOn && !batchRunning,
                                            onCheckedChange = { checked -> toggle(pi.packageName, checked) }
                                        )
                                    }
                                    Text(
                                        text = stringResource(
                                            when {
                                                !gateOn -> R.string.force_dark_status_disabled
                                                isForced -> R.string.force_dark_status_forced
                                                else -> R.string.force_dark_status_unknown
                                            }
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
            }

            if (loading || shown.isEmpty()) {
                if (loading) {
                    CenteredMessage { LoadingIndicator() }
                } else {
                    CenteredMessage {
                        when {
                            !running -> Text(
                                text = stringResource(R.string.apps_needs_shizuku),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )

                            query.isNotBlank() -> Text(
                                text = stringResource(R.string.apps_no_match),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )

                            filter == ForceDarkFilter.FORCED -> Text(
                                text = stringResource(R.string.force_dark_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )

                            filter == ForceDarkFilter.NOT_FORCED -> Text(
                                text = stringResource(R.string.force_dark_none_unforced),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )

                            else -> Text(
                                text = stringResource(R.string.apps_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            ScrollToTopButton(
                listState = listState,
                bottomPadding = bottomPadding,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
    }

    confirmVisibleBatch?.let { wanted ->
        val targets = shown.map { it.packageName }
        AlertDialog(
            onDismissRequest = { if (!batchRunning) confirmVisibleBatch = null },
            title = { Text(stringResource(R.string.force_dark_batch_title)) },
            text = {
                Text(
                    stringResource(
                        if (wanted) R.string.force_dark_batch_force_message
                        else R.string.force_dark_batch_clear_message,
                        targets.size
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (targets.isNotEmpty() && !batchRunning) {
                            batchRunning = true
                            forced = if (wanted) forced + targets else forced - targets.toSet()
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    ForceDark.setForced(targets, wanted)
                                    if (running) targets.forEach { ForceDark.restart(it) }
                                    HidingWatchService.refresh(context)
                                }
                                batchRunning = false
                                confirmVisibleBatch = null
                            }
                        }
                    },
                    enabled = !batchRunning && targets.isNotEmpty()
                ) {
                    Text(stringResource(if (wanted) R.string.force_dark_batch_force else R.string.force_dark_batch_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmVisibleBatch = null }, enabled = !batchRunning) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }
}
