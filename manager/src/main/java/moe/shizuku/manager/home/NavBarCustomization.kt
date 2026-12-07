@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package moe.shizuku.manager.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.ui.Detail

sealed class NavSlot(
    val id: String,
    val label: String,
    val icon: ImageVector
) {
    data class CoreTab(
        val tabIndex: Int,
        val slotId: String,
        val title: String,
        val tabIcon: ImageVector
    ) : NavSlot(slotId, title, tabIcon)

    data class PinnedLab(
        val detail: Detail,
        val title: String,
        val labIcon: ImageVector
    ) : NavSlot("lab:${detail.name}", title, labIcon)
}

object NavBarConfigStore {
    private const val KEY_NAV_SLOTS = "custom_nav_bar_slots"
    private const val KEY_NAV_DOLPHY_MIGRATED = "custom_nav_bar_dolphy_migrated"
    const val MIN_SLOTS = 2
    const val MAX_SLOTS = 6

    val DEFAULT_IDS = listOf("tab:0", "tab:1", "tab:2", "tab:3", "tab:4", "lab:DOLPHY")

    val AVAILABLE_PINNABLE_LABS: List<NavSlot.PinnedLab> = listOf(
        NavSlot.PinnedLab(Detail.DOLPHY, "Dolphy", Icons.Rounded.Memory),
        NavSlot.PinnedLab(Detail.SHELL, "Shell", Icons.Rounded.Terminal),
        NavSlot.PinnedLab(Detail.CAFFEINATE, "Caffeinate", Icons.Rounded.Coffee),
        NavSlot.PinnedLab(Detail.DEBLOATER, "Debloater", Icons.Rounded.CleaningServices),
        NavSlot.PinnedLab(Detail.FREEZER, "Freezer", Icons.Rounded.AcUnit),
        NavSlot.PinnedLab(Detail.APP_OPS, "App Ops", Icons.Rounded.Tune),
        NavSlot.PinnedLab(Detail.LOG, "Logs", Icons.Rounded.ReceiptLong),
        NavSlot.PinnedLab(Detail.DEVICE_INFO, "Device Info", Icons.Rounded.PermDeviceInformation),
        NavSlot.PinnedLab(Detail.FILES, "Files", Icons.Rounded.Folder),
        NavSlot.PinnedLab(Detail.SHIZUWALL, "ShizuWall", Icons.Rounded.Security),
        NavSlot.PinnedLab(Detail.ESSENTIALS, "Essentials", Icons.Rounded.AutoAwesome)
    )

    fun coreTabs(
        homeTitle: String,
        modulesTitle: String,
        labsTitle: String,
        computTitle: String,
        settingsTitle: String
    ): List<NavSlot.CoreTab> = listOf(
        NavSlot.CoreTab(0, "tab:0", homeTitle, Icons.Rounded.Home),
        NavSlot.CoreTab(1, "tab:1", modulesTitle, Icons.Rounded.Apps),
        NavSlot.CoreTab(2, "tab:2", labsTitle, Icons.Rounded.Science),
        NavSlot.CoreTab(3, "tab:3", computTitle, Icons.Rounded.Terminal),
        NavSlot.CoreTab(4, "tab:4", settingsTitle, Icons.Rounded.Settings)
    )

    fun loadSlotIds(): List<String> {
        val prefs = ShizukuSettings.getPreferences()
        val raw = prefs.getString(KEY_NAV_SLOTS, null)
        if (raw.isNullOrBlank()) return DEFAULT_IDS
        val parsed = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (parsed.size !in MIN_SLOTS..MAX_SLOTS) return DEFAULT_IDS
        if (!prefs.getBoolean(KEY_NAV_DOLPHY_MIGRATED, false)) {
            prefs.edit().putBoolean(KEY_NAV_DOLPHY_MIGRATED, true).apply()
            if ("lab:DOLPHY" !in parsed && parsed.size < MAX_SLOTS) {
                val upgraded = parsed + "lab:DOLPHY"
                saveSlotIds(upgraded)
                return upgraded
            }
        }
        return parsed
    }

    fun saveSlotIds(ids: List<String>) {
        val clamped = ids.distinct().take(MAX_SLOTS)
        if (clamped.size < MIN_SLOTS) return
        ShizukuSettings.getPreferences()
            .edit()
            .putString(KEY_NAV_SLOTS, clamped.joinToString(","))
            .apply()
    }

    fun resolveSlots(
        slotIds: List<String>,
        coreTabs: List<NavSlot.CoreTab>
    ): List<NavSlot> {
        val coreById = coreTabs.associateBy { it.id }
        val labById = AVAILABLE_PINNABLE_LABS.associateBy { it.id }
        val resolved = slotIds.mapNotNull { id -> coreById[id] ?: labById[id] }
        return if (resolved.size >= MIN_SLOTS) resolved else coreTabs
    }
}

@Composable
fun CustomizeNavBarSheet(
    currentSlotIds: List<String>,
    coreTabs: List<NavSlot.CoreTab>,
    onApply: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var workingIds by remember(currentSlotIds) { mutableStateOf(currentSlotIds) }
    val allAvailable: List<NavSlot> = remember(coreTabs) {
        coreTabs + NavBarConfigStore.AVAILABLE_PINNABLE_LABS
    }
    val byId = remember(allAvailable) { allAvailable.associateBy { it.id } }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Customize Navigation Bar",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Reorder, toggle tabs, or pin Labs tools (${workingIds.size}/${NavBarConfigStore.MAX_SLOTS}, min ${NavBarConfigStore.MIN_SLOTS})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { workingIds = NavBarConfigStore.DEFAULT_IDS }
                ) {
                    Text("Reset")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    Text(
                        text = "Active Bar Order",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                itemsIndexed(workingIds, key = { _, id -> "active_$id" }) { index, id ->
                    val slot = byId[id] ?: return@itemsIndexed
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(slot.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = slot.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        val mutable = workingIds.toMutableList()
                                        val item = mutable.removeAt(index)
                                        mutable.add(index - 1, item)
                                        workingIds = mutable
                                    }
                                },
                                enabled = index > 0
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up")
                            }
                            IconButton(
                                onClick = {
                                    if (index < workingIds.lastIndex) {
                                        val mutable = workingIds.toMutableList()
                                        val item = mutable.removeAt(index)
                                        mutable.add(index + 1, item)
                                        workingIds = mutable
                                    }
                                },
                                enabled = index < workingIds.lastIndex
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move down")
                            }
                            IconButton(
                                onClick = {
                                    if (workingIds.size > NavBarConfigStore.MIN_SLOTS) {
                                        workingIds = workingIds.filterNot { it == id }
                                    }
                                },
                                enabled = workingIds.size > NavBarConfigStore.MIN_SLOTS
                            ) {
                                Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Remove")
                            }
                        }
                    }
                }

                val inactive = allAvailable.filter { it.id !in workingIds }
                if (inactive.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Pin Labs & Hidden Tabs",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    itemsIndexed(inactive, key = { _, s -> "inactive_${s.id}" }) { _, slot ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(slot.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = slot.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalIconButton(
                                    onClick = {
                                        if (workingIds.size < NavBarConfigStore.MAX_SLOTS) {
                                            workingIds = workingIds + slot.id
                                        }
                                    },
                                    enabled = workingIds.size < NavBarConfigStore.MAX_SLOTS
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Add")
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        NavBarConfigStore.saveSlotIds(workingIds)
                        onApply(workingIds)
                        onDismiss()
                    }
                ) {
                    Text("Save")
                }
            }
        }
    }
}
