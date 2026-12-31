// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.essentials

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class BypassChargingStatus(val label: String) {
    ACTIVE("Active"),
    INACTIVE("Ready (Off)"),
    ROOT_REQUIRED("Root Required"),
    UNSUPPORTED("Unsupported"),
    ERROR("Error")
}

data class BypassNodeSpec(
    val path: String,
    val enableValue: String,
    val disableValue: String,
    val vendorHint: String
)

data class BypassChargingState(
    val status: BypassChargingStatus = BypassChargingStatus.ROOT_REQUIRED,
    val enabled: Boolean = false,
    val supported: Boolean = false,
    val rootAvailable: Boolean = false,
    val pluggedIn: Boolean = false,
    val activeNode: BypassNodeSpec? = null,
    val lastRawValue: String = "",
    val detail: String = "Tap Refresh to check hardware bypass charging support."
)

/**
 * Hardware-honest Bypass Charging controller for Battery Center.
 *
 * Never pretends bypass charging is active: it probes known kernel power_supply nodes
 * using root shell, writes only when a writable node is confirmed, and verifies every
 * state change via immediate read-back.
 */
object BypassChargingEngine {

    private val KNOWN_NODES = listOf(
        BypassNodeSpec(
            path = "/sys/class/power_supply/battery/input_suspend",
            enableValue = "1",
            disableValue = "0",
            vendorHint = "Qualcomm / Pixel / Xiaomi / OnePlus"
        ),
        BypassNodeSpec(
            path = "/sys/class/power_supply/battery/batt_slate_mode",
            enableValue = "1",
            disableValue = "0",
            vendorHint = "Samsung"
        ),
        BypassNodeSpec(
            path = "/sys/class/power_supply/battery/store_mode",
            enableValue = "1",
            disableValue = "0",
            vendorHint = "Samsung (Store Mode)"
        ),
        BypassNodeSpec(
            path = "/sys/class/power_supply/battery/charging_enabled",
            enableValue = "0",
            disableValue = "1",
            vendorHint = "Generic Android Kernel"
        ),
        BypassNodeSpec(
            path = "/sys/class/power_supply/battery/mmi_charging_enable",
            enableValue = "0",
            disableValue = "1",
            vendorHint = "Motorola"
        )
    )

    suspend fun probe(context: Context): BypassChargingState = withContext(Dispatchers.IO) {
        val pluggedIn = isPluggedIn(context)
        val hasRoot = runCatching { Shell.getShell().isRoot }.getOrDefault(false)
        if (!hasRoot) {
            return@withContext BypassChargingState(
                status = BypassChargingStatus.ROOT_REQUIRED,
                enabled = false,
                supported = false,
                rootAvailable = false,
                pluggedIn = pluggedIn,
                detail = "Kernel power_supply bypass nodes require root access. Standard charging limits remain available above."
            )
        }

        for (node in KNOWN_NODES) {
            val check = runCatching { Shell.cmd("[ -w '${node.path}' ] && cat '${node.path}'").exec() }.getOrNull() ?: continue
            if (check.isSuccess) {
                val raw = check.out.firstOrNull()?.trim().orEmpty()
                if (raw.isNotEmpty()) {
                    val isEnabled = raw == node.enableValue
                    return@withContext BypassChargingState(
                        status = if (isEnabled) BypassChargingStatus.ACTIVE else BypassChargingStatus.INACTIVE,
                        enabled = isEnabled,
                        supported = true,
                        rootAvailable = true,
                        pluggedIn = pluggedIn,
                        activeNode = node,
                        lastRawValue = raw,
                        detail = "${node.vendorHint} (${node.path})"
                    )
                }
            }
        }

        BypassChargingState(
            status = BypassChargingStatus.UNSUPPORTED,
            enabled = false,
            supported = false,
            rootAvailable = true,
            pluggedIn = pluggedIn,
            detail = "No writable bypass charging sysfs node was found on this kernel."
        )
    }

    suspend fun setEnabled(context: Context, enable: Boolean): Pair<Boolean, BypassChargingState> =
        withContext(Dispatchers.IO) {
            val current = probe(context)
            if (!current.rootAvailable || !current.supported || current.activeNode == null) {
                return@withContext false to current
            }
            val node = current.activeNode
            val targetVal = if (enable) node.enableValue else node.disableValue
            val writeRes = runCatching { Shell.cmd("echo $targetVal > '${node.path}'").exec() }.getOrNull()
            if (writeRes == null || !writeRes.isSuccess) {
                val err = writeRes?.err?.joinToString(" ")?.ifBlank { "Write rejected by kernel." } ?: "Root shell unavailable."
                return@withContext false to current.copy(
                    status = BypassChargingStatus.ERROR,
                    detail = "Failed writing $targetVal to ${node.path}: $err"
                )
            }
            val readBack = runCatching { Shell.cmd("cat '${node.path}'").exec() }.getOrNull()
            val actual = readBack?.out?.firstOrNull()?.trim().orEmpty()
            val verified = actual == targetVal
            val updated = current.copy(
                status = when {
                    !verified -> BypassChargingStatus.ERROR
                    enable -> BypassChargingStatus.ACTIVE
                    else -> BypassChargingStatus.INACTIVE
                },
                enabled = if (verified) enable else current.enabled,
                lastRawValue = actual,
                pluggedIn = isPluggedIn(context),
                detail = if (verified) {
                    "${node.vendorHint} (${node.path})"
                } else {
                    "Read-back mismatch: wrote $targetVal, read '${actual.ifBlank { "empty" }}'"
                }
            )
            verified to updated
        }

    private fun isPluggedIn(context: Context): Boolean {
        val intent = runCatching {
            context.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        return plugged != 0
    }
}
