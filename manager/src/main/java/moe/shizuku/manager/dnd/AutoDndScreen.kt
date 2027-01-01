package moe.shizuku.manager.dnd

import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoDndScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var enabled by remember { mutableStateOf(false) }
    var currentZen by remember { mutableIntStateOf(0) }
    var targetZen by remember { mutableIntStateOf(1) }
    var selectedApps by remember { mutableStateOf<Set<String>>(emptySet()) }
    var newAppPkg by remember { mutableStateOf("") }
    var scheduleEnabled by remember { mutableStateOf(false) }
    var scheduleStart by remember { mutableIntStateOf(22 * 60) }
    var scheduleEnd by remember { mutableIntStateOf(7 * 60) }
    var scheduleDays by remember { mutableIntStateOf(AutoDndManager.ALL_DAYS) }
    var appRules by remember { mutableStateOf(false) }

    fun refresh() {
        enabled = AutoDndManager.isEnabled(context)
        targetZen = AutoDndManager.getTargetZenMode(context)
        selectedApps = AutoDndManager.getTargetApps(context)
        scheduleEnabled = AutoDndManager.getScheduleEnabled(context)
        scheduleStart = AutoDndManager.getScheduleStartMinute(context)
        scheduleEnd = AutoDndManager.getScheduleEndMinute(context)
        scheduleDays = AutoDndManager.getScheduleDays(context)
        appRules = AutoDndManager.isAppRulesEnabled(context)
        scope.launch { currentZen = AutoDndManager.getCurrentZenMode() }
    }

    fun pickTime(currentMinute: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(
            context,
            { _, hour, minute -> onPicked(hour * 60 + minute) },
            currentMinute / 60,
            currentMinute % 60,
            true
        ).show()
    }

    LaunchedEffect(Unit) {
        refresh()
    }

    val zenModeNames = mapOf(
        0 to "Zen Mode Off (All Notifications)",
        1 to "Priority Interruptions Only",
        2 to "Total Silence (No Vibrations/Sounds)",
        3 to "Alarms Only"
    )

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Auto DND (Zen Mode)", color = ToolboxPalette.TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Configure DND automation where supported. Requires notification policy access.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { refresh() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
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

    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Master Switch Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ToolboxPalette.CardSurface,
                    border = BorderStroke(1.dp, if (enabled) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.Divider)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HexSocketBadge(
                            icon = Icons.Outlined.Bedtime,
                            size = 42.dp,
                            containerColor = if (enabled) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.SocketHoleDark,
                            contentColor = if (enabled) ToolboxPalette.PlugActiveLight else ToolboxPalette.TextSecondary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Auto DND Interruption Guard",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = ToolboxPalette.TextPrimary
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Active Zen State: ${zenModeNames[currentZen] ?: "Mode $currentZen"}",
                                fontSize = 12.sp,
                                color = ToolboxPalette.TextSecondary
                            )
                        }
                        Switch(
                            colors = dndSwitchColors(),
                            checked = enabled,
                            onCheckedChange = { checked ->
                                enabled = checked
                                AutoDndManager.setEnabled(context, checked)
                            }
                        )
                    }
                }
            }

            // Schedule Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ToolboxPalette.CardSurface,
                    border = BorderStroke(1.dp, if (scheduleEnabled) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.Divider)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.EventAvailable, contentDescription = null, tint = ToolboxPalette.TextSecondary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("DND Schedule", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ToolboxPalette.TextPrimary)
                                Text(
                                    if (scheduleEnabled && scheduleDays != 0) {
                                        "Window ${formatMinuteOfDay(scheduleStart)} - ${formatMinuteOfDay(scheduleEnd)}"
                                    } else {
                                        "Apply the DND profile on the selected days"
                                    },
                                    fontSize = 12.sp,
                                    color = ToolboxPalette.TextSecondary
                                )
                            }
                            Switch(
                                colors = dndSwitchColors(),
                                checked = scheduleEnabled,
                                onCheckedChange = { checked ->
                                    scheduleEnabled = checked
                                    AutoDndManager.setScheduleEnabled(context, checked)
                                    AutoDndScheduler.reschedule(context)
                                }
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val dayLabels = listOf("M", "T", "W", "T", "F", "S", "S")
                            dayLabels.forEachIndexed { bit, label ->
                                val selected = (scheduleDays and (1 shl bit)) != 0
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected && scheduleEnabled) ToolboxPalette.ActivePillBg else ToolboxPalette.SocketHoleDark,
                                    onClick = {
                                        if (scheduleEnabled) {
                                            val updated = scheduleDays xor (1 shl bit)
                                            scheduleDays = updated
                                            AutoDndManager.setScheduleDays(context, updated)
                                            AutoDndScheduler.reschedule(context)
                                        }
                                    }
                                ) {
                                    Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                        Text(
                                            label,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected && scheduleEnabled) ToolboxPalette.ActivePillText else ToolboxPalette.TextSecondary
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                                onClick = {
                                    pickTime(scheduleStart) { picked ->
                                        scheduleStart = picked
                                        AutoDndManager.setScheduleStartMinute(context, picked)
                                        AutoDndScheduler.reschedule(context)
                                    }
                                },
                                enabled = scheduleEnabled,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Start ${formatMinuteOfDay(scheduleStart)}")
                            }
                            OutlinedButton(
                                border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                                onClick = {
                                    pickTime(scheduleEnd) { picked ->
                                        scheduleEnd = picked
                                        AutoDndManager.setScheduleEndMinute(context, picked)
                                        AutoDndScheduler.reschedule(context)
                                    }
                                },
                                enabled = scheduleEnabled,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("End ${formatMinuteOfDay(scheduleEnd)}")
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        val activeNow = scheduleEnabled && AutoDndManager.isScheduleActiveNow(context)
                        Text(
                            if (activeNow) "Inside the window now · DND profile is applied"
                            else "Outside the window · normal interruptions are restored",
                            fontSize = 12.sp,
                            color = if (activeNow) ToolboxPalette.SwitchOrange
                            else ToolboxPalette.TextSecondary
                        )
                    }
                }
            }

            // Target Zen Mode Selection Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ToolboxPalette.CardSurface,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.DoNotDisturbOn, contentDescription = null, tint = ToolboxPalette.TextSecondary, modifier = Modifier.size(18.dp))
                            Text(
                                "Triggered DND Profile",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = ToolboxPalette.TextPrimary
                            )
                        }
                        Spacer(Modifier.height(8.dp))

                        listOf(
                            Triple(1, "Priority Only", "Permits stars & callers"),
                            Triple(2, "Total Silence", "Zero sounds, lights, vibration"),
                            Triple(3, "Alarms Only", "Permits morning alarms")
                        ).forEach { (mode, title, subtitle) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        targetZen = mode
                                        AutoDndManager.setTargetZenMode(context, mode)
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = ToolboxPalette.SwitchOrange,
                                        unselectedColor = ToolboxPalette.TextMuted
                                    ),
                                    selected = targetZen == mode,
                                    onClick = {
                                        targetZen = mode
                                        AutoDndManager.setTargetZenMode(context, mode)
                                    }
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = ToolboxPalette.TextPrimary)
                                    Text(subtitle, fontSize = 12.sp, color = ToolboxPalette.TextSecondary)
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ToolboxPalette.ActivePillBg,
                                    contentColor = ToolboxPalette.ActivePillText
                                ),
                                onClick = {
                                    scope.launch {
                                        val ok = AutoDndManager.setZenMode(targetZen)
                                        if (ok) {
                                            Toast.makeText(context, "Zen Mode applied!", Toast.LENGTH_SHORT).show()
                                            refresh()
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Engage Now")
                            }

                            OutlinedButton(
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, ToolboxPalette.Divider),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary),
                                onClick = {
                                    scope.launch {
                                        val ok = AutoDndManager.setZenMode(0)
                                        if (ok) {
                                            Toast.makeText(context, "Zen Mode turned off", Toast.LENGTH_SHORT).show()
                                            refresh()
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Turn Off")
                            }
                        }
                    }
                }
            }

            // Target Apps List
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.SportsEsports, contentDescription = null, tint = ToolboxPalette.TextSecondary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Trigger Apps", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ToolboxPalette.TextPrimary)
                        Text("(Games, Camera, Navigation)", fontSize = 12.sp, color = ToolboxPalette.TextSecondary)
                    }
                    Switch(
                        colors = dndSwitchColors(),
                        checked = appRules,
                        onCheckedChange = { checked ->
                            appRules = checked
                            AutoDndManager.setAppRulesEnabled(context, checked)
                        }
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "App rules need the Essentials accessibility service to see the foreground app.",
                    fontSize = 11.sp,
                    color = ToolboxPalette.TextSecondary
                )
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newAppPkg,
                        onValueChange = { newAppPkg = it },
                        placeholder = { Text("Package (e.g. com.dts.freefireth)", color = ToolboxPalette.TextMuted) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey,
                            unfocusedBorderColor = ToolboxPalette.Divider,
                            focusedTextColor = ToolboxPalette.TextPrimary,
                            unfocusedTextColor = ToolboxPalette.TextPrimary,
                            cursorColor = ToolboxPalette.SwitchOrange,
                            focusedContainerColor = ToolboxPalette.SocketHoleDark,
                            unfocusedContainerColor = ToolboxPalette.SocketHoleDark
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = ToolboxPalette.ActivePillBg,
                            contentColor = ToolboxPalette.ActivePillText
                        ),
                        onClick = {
                            if (newAppPkg.isNotBlank()) {
                                val updated = selectedApps + newAppPkg.trim()
                                selectedApps = updated
                                AutoDndManager.setTargetApps(context, updated)
                                newAppPkg = ""
                            }
                        }
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
            }

            items(selectedApps.toList(), key = { it }) { pkg ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = ToolboxPalette.CardSurface),
                    border = BorderStroke(1.dp, ToolboxPalette.Divider)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(pkg, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = ToolboxPalette.TextPrimary)
                        IconButton(
                            onClick = {
                                val updated = selectedApps - pkg
                                selectedApps = updated
                                AutoDndManager.setTargetApps(context, updated)
                            }
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Remove", tint = ToolboxPalette.SwitchOrange)
                        }
                    }
                }
            }
        }
    }
}

private fun formatMinuteOfDay(minuteOfDay: Int): String =
    String.format("%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)

@Composable
private fun dndSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = ToolboxPalette.ActivePillBg,
    checkedTrackColor = ToolboxPalette.SwitchOrange,
    checkedBorderColor = ToolboxPalette.SwitchOrange,
    uncheckedThumbColor = ToolboxPalette.TextMuted,
    uncheckedTrackColor = ToolboxPalette.SwitchOff,
    uncheckedBorderColor = ToolboxPalette.Divider
)
