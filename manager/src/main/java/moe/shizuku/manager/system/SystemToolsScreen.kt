package moe.shizuku.manager.system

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.shell.LocalShellScreen
import moe.shizuku.manager.ui.screen.LogScreen
import moe.shizuku.manager.ui.screen.ShellScreen
import moe.shizuku.manager.ui.screen.TerminalScreen

enum class SystemToolTab(val label: String, val icon: ImageVector) {
    LOCAL_SHELL("Local Shell", Icons.Outlined.Code),
    TERMINAL_APPS("Terminal Apps", Icons.Rounded.Apps),
    SHELL("Shell", Icons.Rounded.Terminal),
    LOGS("Logs", Icons.AutoMirrored.Outlined.ReceiptLong)
}

/**
 * Dedicated top-level System Tool hub using compact Material 3 pill-style tabs.
 * Consolidates Local Shell, Terminal Apps, Interactive Shell, and Logs cleanly without
 * nesting redundant app bars or overlapping bottom navigation.
 */
@Composable
fun SystemToolsScreen(
    initialTab: Int? = null,
    onInitialTabConsumed: () -> Unit = {},
    bottomPadding: Dp = 104.dp
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(initialTab) {
        if (initialTab != null && initialTab in SystemToolTab.entries.indices) {
            selectedTab = initialTab
            onInitialTabConsumed()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "System Tools",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = SystemToolTab.entries[selectedTab].label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Compact Material 3 pill-style tab bar (scrollable on narrow screens, fills width cleanly).
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SystemToolTab.entries.forEachIndexed { index, tab ->
                    val selected = selectedTab == index
                    Surface(
                        modifier = Modifier.clickable { selectedTab = index },
                        shape = CircleShape,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tab.label,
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

        Spacer(Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when (SystemToolTab.entries[selectedTab]) {
                SystemToolTab.LOCAL_SHELL -> LocalShellScreen(
                    bottomPadding = bottomPadding,
                    embedded = true,
                    onBack = {}
                )
                SystemToolTab.TERMINAL_APPS -> TerminalScreen(
                    bottomPadding = bottomPadding,
                    embedded = true,
                    onBack = {}
                )
                SystemToolTab.SHELL -> ShellScreen(
                    bottomPadding = bottomPadding,
                    embedded = true,
                    onBack = null
                )
                SystemToolTab.LOGS -> LogScreen(
                    bottomPadding = bottomPadding,
                    embedded = true,
                    onBack = {}
                )
            }
        }
    }
}
