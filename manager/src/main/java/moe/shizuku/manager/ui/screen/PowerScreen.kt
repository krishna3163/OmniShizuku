package moe.shizuku.manager.ui.screen

import android.os.Build
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.topjohnwu.superuser.Shell
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.AppConstants
import moe.shizuku.manager.R
import moe.shizuku.manager.deviceowner.DeviceOwnerManager
import moe.shizuku.manager.ui.component.ScrollToTopButton
import moe.shizuku.manager.ui.component.SegmentedColumn
import moe.shizuku.manager.ui.component.SegmentedListItem
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.utils.Diag
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.runShellCommand

/**
 * The two groups the menu is split into.
 *
 * The everyday actions are the ones a phone has a power button for; the advanced ones either
 * leave the phone somewhere it will not come back from on its own, or need root. Keeping them
 * apart means the menu a person uses every day is the same length it always was.
 */
private enum class PowerSection(@StringRes val titleRes: Int) {
    MAIN(R.string.power_section_main),
    ADVANCED(R.string.power_section_advanced)
}

/**
 * One action the shell can take on the device's power state.
 *
 * Every command here is one the shell is allowed to issue, which is why most of this exists
 * without root: `svc power` goes through PowerManager with the shell's REBOOT permission, and
 * `input` injects the sleep key the same way a keyboard would. The exceptions say so: the soft
 * reboot and the System UI restart are init's and the system's own, and locking is a device
 * admin's.
 */
private enum class PowerAction(
    @StringRes val titleRes: Int,
    @StringRes val summaryRes: Int,
    /** The shell command, or null when this app carries the action out itself. */
    val command: String?,
    @StringRes val confirmRes: Int? = null,
    val section: PowerSection = PowerSection.MAIN,
    /** Only root can send this one. */
    val rootOnly: Boolean = false,
    /** The first Android version that knows the reboot target, or 0 for every version. */
    val sinceSdk: Int = 0,
    /** The manufacturers that implement the mode; empty means every phone. */
    val manufacturers: List<String> = emptyList(),
    /** Runs through the device admin API rather than a shell command. */
    val deviceAdmin: Boolean = false
) {
    REBOOT(
        R.string.power_reboot,
        R.string.power_reboot_summary,
        "svc power reboot",
        R.string.power_reboot_confirm
    ),

    RECOVERY(
        R.string.power_recovery,
        R.string.power_recovery_summary,
        "svc power reboot recovery",
        R.string.power_recovery_confirm
    ),

    BOOTLOADER(
        R.string.power_bootloader,
        R.string.power_bootloader_summary,
        "svc power reboot bootloader",
        R.string.power_bootloader_confirm
    ),

    /**
     * Kills the process behind the status bar, navigation bar and notification shade; the
     * platform starts it again on its own, so this is the least destructive way out of an
     * interface that has stopped drawing. Root only: one app cannot kill another app's process,
     * and SystemUI is not this app.
     */
    RESTART_SYSTEM_UI(
        R.string.power_restart_system_ui,
        R.string.power_restart_system_ui_summary,
        "pkill -f com.android.systemui",
        rootOnly = true
    ),

    /**
     * Locked through the device admin's own API, so it locks without pretending to press the
     * power button - which also turns the screen back on when it is already off.
     */
    LOCK(
        R.string.power_lock,
        R.string.power_lock_summary,
        null,
        deviceAdmin = true
    ),

    /**
     * The display going off is the sleep: the platform suspends on its own once nothing is
     * asking it to stay awake, and the power button undoes it.
     */
    SCREEN_OFF(
        R.string.power_screen_off,
        R.string.power_screen_off_summary,
        "input keyevent 223"
    ),

    POWER_OFF(
        R.string.power_off,
        R.string.power_off_summary,
        "svc power shutdown",
        R.string.power_off_confirm
    ),

    /**
     * Restarts the framework, not the kernel: every app and the system UI come back, the phone
     * does not. Root only, because `ctl.restart` is a property of init's own and the adb shell
     * identity is not allowed to write it.
     */
    SOFT_REBOOT(
        R.string.power_soft_reboot,
        R.string.power_soft_reboot_summary,
        "setprop ctl.restart zygote",
        R.string.power_soft_reboot_confirm,
        section = PowerSection.ADVANCED,
        rootOnly = true
    ),

    /** Userspace fastboot, where dynamic partitions are flashed; Android 10 and newer. */
    FASTBOOTD(
        R.string.power_fastbootd,
        R.string.power_fastbootd_summary,
        "svc power reboot fastboot",
        R.string.power_fastbootd_confirm,
        section = PowerSection.ADVANCED,
        sinceSdk = 29
    ),

    SAFE_MODE(
        R.string.power_safe_mode,
        R.string.power_safe_mode_summary,
        "svc power reboot safemode",
        R.string.power_safe_mode_confirm,
        section = PowerSection.ADVANCED
    ),

    /**
     * Not a platform mode: it exists where the manufacturer says so. Offering it on a phone that
     * does not know the target would be a reboot into nothing, so the row is absent there rather
     * than disabled - there is no setting that would make it work.
     */
    DOWNLOAD(
        R.string.power_download,
        R.string.power_download_summary,
        "svc power reboot download",
        R.string.power_download_confirm,
        section = PowerSection.ADVANCED,
        manufacturers = listOf("samsung", "lge")
    )
}

/** Why [action] cannot run right now, or null when it can. */
private fun unavailableReason(
    action: PowerAction,
    running: Boolean,
    rooted: Boolean,
    admin: Boolean
): Int? = when {
    action.sinceSdk > 0 && Build.VERSION.SDK_INT < action.sinceSdk -> R.string.power_needs_android
    action.deviceAdmin && !admin -> R.string.power_needs_admin
    action.rootOnly && !rooted -> R.string.power_needs_root
    action.command != null && !action.rootOnly && !running -> R.string.power_needs_shizuku
    else -> null
}

/**
 * Whether this phone has the mode at all.
 *
 * Download mode is the manufacturer's, not Android's: the row is left out where nothing would
 * answer the reboot target, because no setting on such a phone would make it work.
 */
private fun PowerAction.supported(): Boolean =
    manufacturers.isEmpty() || manufacturers.any { it.equals(Build.MANUFACTURER, ignoreCase = true) }

/**
 * The power menu, for the things the device's own panel does not offer.
 *
 * A reboot is destructive in the way that matters here: everything unsaved is gone, and a
 * reboot to the bootloader leaves a phone that will not start until it is connected to a
 * computer. Those ask before they run. Turning the screen off does not, because the power
 * button is right there.
 *
 * Nothing is read back. A reboot ends the shell that asked for it, and `input` prints nothing,
 * so the only confirmation either can offer is the device doing it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PowerScreen(bottomPadding: Dp, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(ShizukuStateMachine.isRunning()) }
    var rooted by remember { mutableStateOf(false) }
    // Locking goes through the device admin, so whether it is active decides that one row.
    var admin by remember { mutableStateOf(DeviceOwnerManager.isAdminActive(context)) }
    var confirming by remember { mutableStateOf<PowerAction?>(null) }

    // Asked of the binder rather than of the last known state: the screen can be opened after
    // the server went away and nothing noticed.
    fun refresh() {
        scope.launch {
            // The binder first, because it is the quick one and it decides most of the rows.
            // The root probe can spend seconds waiting on `su` where there is no root, and it
            // must not hold the rest of the screen behind it.
            running = withContext(Dispatchers.IO) {
                ShizukuStateMachine.update() == ShizukuStateMachine.State.RUNNING
            }
            // Asked without asking: neither check raises a prompt, so opening a power menu
            // cannot put a root dialog over the phone. `isAppGrantedRoot` answers only for a
            // grant this process has already used, so the su binary Magisk, KernelSU and
            // APatch all install is the second half: it says the phone is rooted even before
            // this app has needed root, and the prompt, if one is due, comes when the row is
            // tapped rather than when the screen is opened.
            rooted = withContext(Dispatchers.IO) {
                runCatching {
                    Shell.isAppGrantedRoot() == true || File("/system/bin/su").exists()
                }.getOrDefault(false)
            }
            // Read again on the way back: the admin can be turned off in Settings while this
            // screen is in the background, and a lock row that no longer works must say so.
            admin = DeviceOwnerManager.isAdminActive(context)
        }
    }

    LaunchedEffect(Unit) { refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }

    fun send(action: PowerAction) {
        val reason = unavailableReason(action, ShizukuStateMachine.isRunning(), rooted, admin)
        if (reason != null) {
            Toast.makeText(context, reason, Toast.LENGTH_SHORT).show()
            return
        }

        val command = action.command ?: return

        Diag.info(AppConstants.TAG, "power: ${action.name}")

        // The lock is not a shell command: it is the device admin locking the phone the way a
        // policy does, which is the only way to do it without pressing the power button.
        if (action.deviceAdmin) {
            scope.launch {
                val locked = withContext(Dispatchers.IO) {
                    runCatching {
                        DeviceOwnerManager.getDpm(context).lockNow(0)
                    }.onFailure {
                        Diag.warn(AppConstants.TAG, "${action.name} failed", it)
                    }.isSuccess
                }
                if (!locked) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.power_failed, context.getString(action.titleRes)),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            return
        }

        scope.launch {
            val sent = withContext(Dispatchers.IO) {
                // No result to read: the reboot ends the shell that sent it, and the sleep key
                // has nothing to say. The device doing it is the confirmation.
                if (action.rootOnly) {
                    // Root's own shell rather than Shizuku's: `ctl.restart` belongs to init, and
                    // the shell identity Shizuku runs as is refused it. The one answer worth
                    // reading is whether root itself was refused, which is what a denial looks
                    // like here.
                    runCatching { Shell.cmd(command).exec() }
                        .onFailure { Diag.warn(AppConstants.TAG, "${action.name} failed", it) }
                        .getOrNull()
                        ?.isSuccess == true
                } else {
                    runShellCommand(command)
                    true
                }
            }
            // A successful soft reboot takes the app down before this is drawn, so this only
            // ever appears when the command did not run at all.
            if (!sent && action.rootOnly) {
                Toast.makeText(
                    context,
                    context.getString(R.string.power_failed, context.getString(action.titleRes)),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    confirming?.let { action ->
        val message = action.confirmRes ?: return@let
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(stringResource(R.string.power_confirm_title)) },
            text = { Text(stringResource(message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = null
                        send(action)
                    }
                ) {
                    Text(stringResource(R.string.power_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(stringResource(R.string.tab_power))
                    Text(
                        text = stringResource(R.string.labs_power_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            },
            windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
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
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Info,
                                contentDescription = null,
                                tint = if (running || rooted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(
                                    when {
                                        running -> R.string.power_description
                                        rooted -> R.string.power_needs_shizuku_rooted
                                        else -> R.string.power_needs_shizuku
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (running || rooted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                PowerSection.entries.forEach { section ->
                    val actions = PowerAction.entries.filter {
                        it.section == section && it.supported()
                    }
                    if (actions.isEmpty()) return@forEach

                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp)
                        ) {
                            Icon(
                                if (section == PowerSection.MAIN) Icons.Outlined.Bolt else Icons.Outlined.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(section.titleRes),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            actions.chunked(2).forEach { rowActions ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowActions.forEach { action ->
                                        val reason = unavailableReason(action, running, rooted, admin)
                                        val enabled = reason == null
                                        val (actionIcon, accent) = powerActionVisual(action)
                                        Surface(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(18.dp),
                                            color = accent.copy(alpha = 0.08f),
                                            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                                            onClick = {
                                                if (enabled) {
                                                    if (action.confirmRes != null) confirming = action
                                                    else send(action)
                                                }
                                            }
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Surface(
                                                        modifier = Modifier.size(34.dp),
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = accent.copy(alpha = 0.22f)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(actionIcon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                                        }
                                                    }
                                                    Text(
                                                        text = stringResource(action.titleRes),
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 2
                                                    )
                                                }
                                                Text(
                                                    text = stringResource(action.summaryRes),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 3
                                                )
                                                if (reason != null) {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = Color(0xFF78350F).copy(alpha = 0.45f),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(14.dp))
                                                            Text(
                                                                text = stringResource(reason),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = Color(0xFFFEF3C7)
                                                            )
                                                        }
                                                    }
                                                } else if (action == PowerAction.POWER_OFF) {
                                                    Button(
                                                        onClick = {
                                                            if (action.confirmRes != null) confirming = action
                                                            else send(action)
                                                        },
                                                        shape = RoundedCornerShape(999.dp),
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444), contentColor = Color.White),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Run")
                                                    }
                                                } else {
                                                    FilledTonalButton(
                                                        onClick = {
                                                            if (action.confirmRes != null) confirming = action
                                                            else send(action)
                                                        },
                                                        shape = RoundedCornerShape(999.dp),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Run")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (rowActions.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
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
}

private fun powerActionVisual(action: PowerAction): Pair<ImageVector, Color> = when (action) {
    PowerAction.REBOOT -> Icons.Outlined.RestartAlt to Color(0xFF8B5CF6)
    PowerAction.RECOVERY -> Icons.Outlined.Build to Color(0xFF60A5FA)
    PowerAction.BOOTLOADER -> Icons.Outlined.Terminal to Color(0xFF38BDF8)
    PowerAction.RESTART_SYSTEM_UI -> Icons.Outlined.Refresh to Color(0xFF34D399)
    PowerAction.LOCK -> Icons.Outlined.Lock to Color(0xFF818CF8)
    PowerAction.SCREEN_OFF -> Icons.Outlined.ScreenLockPortrait to Color(0xFF60A5FA)
    PowerAction.POWER_OFF -> Icons.Outlined.PowerSettingsNew to Color(0xFFEF4444)
    PowerAction.SOFT_REBOOT -> Icons.Outlined.RestartAlt to Color(0xFFA78BFA)
    PowerAction.FASTBOOTD -> Icons.Outlined.Terminal to Color(0xFF38BDF8)
    PowerAction.SAFE_MODE -> Icons.Outlined.Shield to Color(0xFF34D399)
    PowerAction.DOWNLOAD -> Icons.Outlined.Bolt to Color(0xFF60A5FA)
}
