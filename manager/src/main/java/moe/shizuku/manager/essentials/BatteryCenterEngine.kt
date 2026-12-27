package moe.shizuku.manager.essentials

import android.content.Context
import android.os.BatteryManager
import com.sameerasw.essentials.utils.battery.BatteryInfoUtil

data class RealBatteryStats(
    val level: Int = 0,
    val isCharging: Boolean = false,
    val statusLabel: String = "Unknown",
    /** Positive while charging, negative while discharging, as the fuel gauge reports it. */
    val currentMa: Int = 0,
    val powerWatts: Float = 0f,
    val temperatureCelsius: Float = 0f,
    val voltageMv: Int = 0,
    val health: String = "Unknown",
    val technology: String = "Li-ion",
    val cycleCount: Int = -1,
    /** Estimated full-charge capacity, when the kernel or the vendor publishes it. */
    val capacityMah: Int? = null,
    val designCapacityMah: Int? = null,
    val healthPercent: Int? = null,
    val chargeTimeRemainingMs: Long? = null,
    val estimatedRemainingMs: Long? = null
) {
    val wearPercent: Int? get() = healthPercent?.let { (100 - it).coerceIn(0, 100) }
}

/**
 * Battery Center & Guard engine.
 *
 * Everything is read through Android's own battery service, with the power_supply sysfs and
 * `dumpsys battery` values that Essentials already parses for capacity and cycle count. Health is
 * only shown as a percentage when the device publishes state of health or both the present and the
 * design capacity; otherwise the screen says it is unavailable rather than guessing from the age of
 * the phone.
 */
object BatteryCenterEngine {
    fun getBatteryStats(context: Context): RealBatteryStats {
        val basic = BatteryInfoUtil.getBasicDetails(context)
        val details = BatteryInfoUtil.fetchAdvancedDetails(context, basic)
        val level = if (details.scale > 0) (details.level * 100 / details.scale).coerceAtLeast(0) else 0
        val isCharging = details.status == BatteryManager.BATTERY_STATUS_CHARGING ||
            details.status == BatteryManager.BATTERY_STATUS_FULL

        val health = when (details.health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Failure"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }

        val voltage = if (details.voltageNow != null && details.voltageNow > 0) {
            (details.voltageNow / 1000).toInt()
        } else {
            details.voltage
        }
        val currentMa = details.currentNowMa ?: 0
        val watts = kotlin.math.abs(currentMa) * voltage / 1_000_000f

        val capacity = normalizeToMah(details.chargeFull)
        val design = normalizeToMah(details.chargeFullDesign)
        val healthPercent = details.stateOfHealth?.takeIf { it in 1..100 }
            ?: if (capacity != null && design != null && design > 0) {
                ((capacity.toLong() * 100L) / design.toLong()).toInt().coerceIn(1, 100)
            } else {
                null
            }

        // Discharge time from the charge actually left and the current the gauge reports. It is an
        // estimate at the present draw, not a promise: the draw changes as soon as the screen does.
        val remainingMs = if (!isCharging && currentMa < 0 && capacity != null && capacity > 0) {
            val mahLeft = capacity.toLong() * level / 100
            val hours = mahLeft.toDouble() / -currentMa
            (hours * 3_600_000).toLong().takeIf { it in 1..172_800_000 }
        } else {
            null
        }

        return RealBatteryStats(
            level = level,
            isCharging = isCharging,
            statusLabel = when (details.status) {
                BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
                BatteryManager.BATTERY_STATUS_FULL -> "Full"
                BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
                BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not charging"
                else -> "Unknown"
            },
            currentMa = currentMa,
            powerWatts = watts,
            temperatureCelsius = details.temperature / 10f,
            voltageMv = voltage,
            health = health,
            technology = details.technology,
            cycleCount = details.cycleCount ?: -1,
            capacityMah = capacity,
            designCapacityMah = design,
            healthPercent = healthPercent,
            chargeTimeRemainingMs = details.chargeTimeRemainingMs,
            estimatedRemainingMs = remainingMs
        )
    }

    /**
     * Normalizes kernel/vendor capacity readings to mAh regardless of whether the device
     * reports in microamp-hours (e.g. 4,500,000) or milliamps-hours (e.g. 4,500).
     */
    internal fun normalizeToMah(raw: Long?): Int? {
        if (raw == null || raw <= 0L) return null
        return when {
            raw > 50_000L -> (raw / 1000L).toInt().takeIf { it in 500..50_000 }
            raw in 500L..50_000L -> raw.toInt()
            else -> null
        }
    }
}
