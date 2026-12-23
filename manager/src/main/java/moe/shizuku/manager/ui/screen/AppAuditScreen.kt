package moe.shizuku.manager.ui.screen

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.manage.AppAudit
import moe.shizuku.manager.manage.AppAuditResult
import moe.shizuku.manager.manage.InstalledPackages
import moe.shizuku.manager.manage.RiskLevel
import moe.shizuku.manager.manage.UnusedApp
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.theme.OmniDesignTokens

/**
 * The audit behind the Apps list's shield: which apps hold sensitive access, which have not been
 * opened in months, and a report that can leave the device.
 *
 * Everything here is derived from what the platform reports. The score is an access count, shown
 * with that wording, because a risk number that reads like a verdict would be a lie about what a
 * permission table can know.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppAuditScreen(
    bottomPadding: Dp,
    onBack: () -> Unit,
    onOpenApp: (String) -> Unit
) {
    val context = LocalContext.current

    var loading by remember { mutableStateOf(true) }
    var results by remember { mutableStateOf<List<AppAuditResult>>(emptyList()) }
    var unused by remember { mutableStateOf<List<UnusedApp>>(emptyList()) }
    var usageAccess by remember { mutableStateOf(false) }
    var tab by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var shareMenu by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        loading = true
        val data = withContext(Dispatchers.IO) {
            val apps = InstalledPackages.all(context, 0).filter {
                it.applicationInfo?.let { info ->
                    (info.flags and ApplicationInfo.FLAG_INSTALLED) != 0
                } == true
            }.distinctBy { it.packageName }
            Triple(
                AppAudit.audit(context, apps),
                apps,
                AppAudit.hasUsageAccess(context)
            )
        }
        results = data.first
        usageAccess = data.third
        unused = withContext(Dispatchers.IO) { AppAudit.unused(context, data.second) }
        report = withContext(Dispatchers.IO) {
            AppAudit.toJson(data.first, unused)
        }
        loading = false
    }

    fun share(text: String, mime: String, subject: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(intent, subject))
        }.onFailure {
            Toast.makeText(context, "No app to share the report with", Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("App audit")
                    Text(
                        "Granted access, measured from the platform's own records.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                IconButton(onClick = { shareMenu = true }) {
                    Icon(Icons.Filled.Share, contentDescription = "Export report")
                }
                DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Share JSON report") },
                        onClick = {
                            shareMenu = false
                            share(report, "application/json", "App permission report")
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Share CSV report") },
                        onClick = {
                            shareMenu = false
                            share(AppAudit.toCsv(results), "text/csv", "App permission report")
                        }
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = tab == 0,
                onClick = { tab = 0 },
                label = { Text("Sensitive access") }
            )
            FilterChip(
                selected = tab == 1,
                onClick = { tab = 1 },
                label = { Text("Unused (${unused.size})") }
            )
        }

        if (loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }

        if (tab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(
                        "The score adds up granted sensitive permissions and special access. It describes reach, not behaviour: a scanner with the camera and a spy with the camera score the same.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                itemsIndexed(results, key = { index, result -> "${result.packageName}#$index" }) { _, result ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenApp(result.packageName) },
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        result.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        result.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    "${result.score}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = when (result.level) {
                                        RiskLevel.HIGH -> MaterialTheme.colorScheme.error
                                        RiskLevel.MEDIUM -> OmniDesignTokens.colors.warning
                                        RiskLevel.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Text(
                                result.level.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = when (result.level) {
                                    RiskLevel.HIGH -> MaterialTheme.colorScheme.error
                                    RiskLevel.MEDIUM -> OmniDesignTokens.colors.warning
                                    RiskLevel.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            if (result.grants.isNotEmpty()) {
                                Text(
                                    result.grants.joinToString(" · ") { it.label },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(
                        if (usageAccess) {
                            "User apps not opened in the last 60 days, using the platform's last-use time."
                        } else {
                            "User apps not updated in 60 days. Usage access is not granted, so this uses last-update time, not when the app was last opened."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (unused.isEmpty()) {
                    item {
                        Text(
                            "Nothing here.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp)
                        )
                    }
                }
                itemsIndexed(unused, key = { index, app -> "${app.packageName}#$index" }) { _, app ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenApp(app.packageName) },
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                app.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                DateFormat.getDateInstance().format(Date(app.lastActiveMs)) +
                                    if (app.fromUsageStats) " · last opened" else " · last updated",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                app.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                item {
                    if (!usageAccess) {
                        OmniPrimaryButton(
                            onClick = { onOpenApp(context.packageName) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("About usage access") }
                    }
                }
            }
        }
    }
}
