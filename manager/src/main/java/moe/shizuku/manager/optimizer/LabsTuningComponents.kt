package moe.shizuku.manager.optimizer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.debloater.UadDatabase
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

internal enum class HubThemeMode(val id: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark")
}

internal data class LabsHubPreferences(
    val themeMode: HubThemeMode = HubThemeMode.SYSTEM,
    val dynamicColors: Boolean = false,
    val amoledBlack: Boolean = false,
    val telemetryEnabled: Boolean = true,
    val telemetryIntervalMs: Long = 1200L,
    val useCelsius: Boolean = true,
    val defaultDebloatFreeze: Boolean = true,
    val confirmOptimizations: Boolean = true,
    val includePreReleaseBuilds: Boolean = false,
    val autoCheckUpdatesOnLaunch: Boolean = true
)

internal object LabsHubPrefsStore {
    private const val PREF_NAME = "omnishizuku_labs_hub_prefs_v1"

    fun load(context: Context): LabsHubPreferences {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val modeId = sp.getString("theme_mode", HubThemeMode.SYSTEM.id)
        return LabsHubPreferences(
            themeMode = HubThemeMode.entries.firstOrNull { it.id == modeId } ?: HubThemeMode.SYSTEM,
            dynamicColors = sp.getBoolean("dynamic_colors", false),
            amoledBlack = sp.getBoolean("amoled_black", false),
            telemetryEnabled = sp.getBoolean("telemetry_enabled", true),
            telemetryIntervalMs = sp.getLong("telemetry_interval_ms", 1200L),
            useCelsius = sp.getBoolean("use_celsius", true),
            defaultDebloatFreeze = sp.getBoolean("debloat_freeze", true),
            confirmOptimizations = sp.getBoolean("confirm_opt", true),
            includePreReleaseBuilds = sp.getBoolean("include_prerelease", false),
            autoCheckUpdatesOnLaunch = sp.getBoolean("auto_check_updates", true)
        )
    }

    fun save(context: Context, prefs: LabsHubPreferences) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString("theme_mode", prefs.themeMode.id)
            .putBoolean("dynamic_colors", prefs.dynamicColors)
            .putBoolean("amoled_black", prefs.amoledBlack)
            .putBoolean("telemetry_enabled", prefs.telemetryEnabled)
            .putLong("telemetry_interval_ms", prefs.telemetryIntervalMs)
            .putBoolean("use_celsius", prefs.useCelsius)
            .putBoolean("debloat_freeze", prefs.defaultDebloatFreeze)
            .putBoolean("confirm_opt", prefs.confirmOptimizations)
            .putBoolean("include_prerelease", prefs.includePreReleaseBuilds)
            .putBoolean("auto_check_updates", prefs.autoCheckUpdatesOnLaunch)
            .apply()
    }
}

internal fun formatHubTemp(tempC: Float?, useCelsius: Boolean): String {
    if (tempC == null) return "N/A"
    return if (useCelsius) {
        String.format(Locale.US, "%.1f°C", tempC)
    } else {
        String.format(Locale.US, "%.1f°F", tempC * 9f / 5f + 32f)
    }
}

internal fun isOptimizationActive(itemState: OptimizationFeatureState): Boolean {
    val expected = itemState.spec.expectedAppliedValue?.trim()?.lowercase(Locale.US) ?: return false
    val current = itemState.currentValue.trim().lowercase(Locale.US)
    return current == expected ||
        (expected == "1" && current == "true") ||
        (expected == "0" && current == "false") ||
        (expected == "enabled" && current == "1")
}

internal fun safetyBadgeColor(safety: SafetyLevel, experimental: Boolean, scheme: ColorScheme): Color = when {
    experimental -> scheme.error
    safety == SafetyLevel.SAFE -> Color(0xFF2E9E5B)
    safety == SafetyLevel.MODERATE -> Color(0xFF3A82F6)
    safety == SafetyLevel.ADVANCED -> Color(0xFFF59E0B)
    else -> scheme.primary
}

internal data class GitHubReleaseCheckResult(
    val tag: String?,
    val isPreRelease: Boolean,
    val htmlUrl: String?,
    val error: String? = null
)

internal suspend fun checkLatestGitHubRelease(includePreRelease: Boolean): GitHubReleaseCheckResult =
    withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("https://api.github.com/repos/krishna3163/OmniShizuku/releases?per_page=10")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "OmniShizuku-Android")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext GitHubReleaseCheckResult(null, false, null, "HTTP $code")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val pre = obj.optBoolean("prerelease", false)
                if (!pre || includePreRelease) {
                    return@withContext GitHubReleaseCheckResult(
                        tag = obj.optString("tag_name").ifBlank { null },
                        isPreRelease = pre,
                        htmlUrl = obj.optString("html_url").ifBlank { null }
                    )
                }
            }
            GitHubReleaseCheckResult(null, false, null, "No matching releases found")
        } catch (e: Exception) {
            GitHubReleaseCheckResult(null, false, null, e.message ?: "Network error")
        } finally {
            conn?.disconnect()
        }
    }

@Composable
internal fun ExpressiveHubCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    cornerRadius: Dp = 20.dp,
    border: BorderStroke? = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = containerColor),
            border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = containerColor),
            border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

@Composable
internal fun HubSectionHeader(title: String, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(Locale.US),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            color = MaterialTheme.colorScheme.primary
        )
        trailing?.invoke()
    }
}

@Composable
internal fun HubIconBadge(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
    size: Dp = 42.dp
) {
    Box(
        modifier = Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
internal fun SafetyPillBadge(safety: SafetyLevel, experimental: Boolean = false) {
    val accent = safetyBadgeColor(safety, experimental, MaterialTheme.colorScheme)
    val label = if (experimental) "Experimental" else safety.label
    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(0.5.dp, accent.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(accent))
            Text(text = label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = accent)
        }
    }
}

@Composable
internal fun SegmentedPillBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                Surface(
                    onClick = { onSelect(idx) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(50),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                ) {
                    Box(modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun OptimizationScoreGauge(
    score: Int,
    accentColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedSweep by animateFloatAsState(
        targetValue = (score.coerceIn(0, 100) / 100f) * 260f,
        animationSpec = tween(durationMillis = 700),
        label = "ScoreGaugeSweep"
    )
    Box(modifier = modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(trackColor, 140f, 260f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(accentColor, 140f, animatedSweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(score.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
            Text("/ 100", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun TelemetryMetricCard(
    title: String,
    value: String,
    subtitle: String,
    progress: Float,
    accentColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450),
        label = "TelemetryBar"
    )
    ExpressiveHubCard(modifier = modifier, cornerRadius = 18.dp, onClick = onClick) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
        }
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        LinearWavyProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
            color = accentColor,
            trackColor = accentColor.copy(alpha = 0.16f)
        )
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = accentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HubIconBadge(icon = icon)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun UadDatabaseActionRow(context: Context) {
    val scope = rememberCoroutineScope()
    var syncing by remember { mutableStateOf(false) }
    var statusText by remember {
        mutableStateOf(
            if (UadDatabase.hasSyncedDatabase(context)) "Local database synced from GitHub"
            else "Update 1,500+ bloatware definitions directly from GitHub"
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HubIconBadge(icon = Icons.Outlined.CloudDownload)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("UAD Next-Gen Database", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledTonalButton(
            onClick = {
                if (syncing) return@FilledTonalButton
                syncing = true
                scope.launch {
                    val result = UadDatabase.syncOnlineDatabase(context)
                    syncing = false
                    result.onSuccess { count ->
                        statusText = "Synced $count package definitions"
                        Toast.makeText(context, "UAD database updated ($count entries)", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        statusText = "Sync failed: ${err.message ?: "network error"}"
                        Toast.makeText(context, "UAD sync failed", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            enabled = !syncing,
            shape = RoundedCornerShape(50)
        ) {
            if (syncing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Text("Update")
            }
        }
    }
}

@Composable
internal fun UpdatesDistributionCard(
    context: Context,
    prefs: LabsHubPreferences,
    onUpdatePrefs: (LabsHubPreferences) -> Unit
) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("GitHub Releases (OmniShizuku)") }
    var latestUrl by remember { mutableStateOf<String?>(null) }

    val runCheck: () -> Unit = {
        if (!checking) {
            checking = true
            scope.launch {
                val res = checkLatestGitHubRelease(prefs.includePreReleaseBuilds)
                checking = false
                if (res.tag != null) {
                    val kind = if (res.isPreRelease) "pre-release" else "stable"
                    statusText = "Latest $kind: ${res.tag}"
                    latestUrl = res.htmlUrl
                } else {
                    statusText = "Check failed: ${res.error ?: "unknown error"}"
                }
            }
        }
    }

    LaunchedEffect(prefs.autoCheckUpdatesOnLaunch, prefs.includePreReleaseBuilds) {
        if (prefs.autoCheckUpdatesOnLaunch) {
            runCheck()
        }
    }

    ExpressiveHubCard {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HubIconBadge(icon = Icons.Outlined.SystemUpdate)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Check for Updates", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(
                onClick = {
                    val url = latestUrl
                    if (url != null) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            .onFailure { Toast.makeText(context, "Unable to open browser", Toast.LENGTH_SHORT).show() }
                    } else {
                        runCheck()
                    }
                },
                enabled = !checking,
                shape = RoundedCornerShape(50)
            ) {
                if (checking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (latestUrl != null) "Open" else "Check")
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        SettingsSwitchRow(
            icon = Icons.Outlined.Science,
            title = "Include Pre-Release Builds",
            subtitle = "Check for experimental betas, release candidates, and preview releases",
            checked = prefs.includePreReleaseBuilds,
            onCheckedChange = {
                latestUrl = null
                onUpdatePrefs(prefs.copy(includePreReleaseBuilds = it))
            }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        SettingsSwitchRow(
            icon = Icons.Outlined.Autorenew,
            title = "Auto-Check on App Launch",
            subtitle = "Query GitHub for new releases automatically when it starts",
            checked = prefs.autoCheckUpdatesOnLaunch,
            onCheckedChange = { onUpdatePrefs(prefs.copy(autoCheckUpdatesOnLaunch = it)) }
        )
    }
}
