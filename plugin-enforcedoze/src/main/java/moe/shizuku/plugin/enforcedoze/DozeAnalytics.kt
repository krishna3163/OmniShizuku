package moe.shizuku.plugin.enforcedoze

data class DozeAnalyticsSummary(
    val totalDurationMs: Long = 0L,
    val idleEntryCount: Int = 0,
    val idleExitCount: Int = 0,
    val batteryDrainPercent: Int? = null
)

object DozeAnalytics {
    private data class Event(
        val timestamp: Long,
        val batteryLevel: Int?,
        val entering: Boolean
    )

    fun summarize(records: Set<String>, nowMs: Long): DozeAnalyticsSummary {
        val events = records.mapNotNull(::parseEvent).sortedBy(Event::timestamp)
        var activeSince: Event? = null
        var totalDurationMs = 0L
        var entryCount = 0
        var exitCount = 0
        var batteryDrainPercent = 0
        var hasBatterySample = false

        for (event in events) {
            if (event.entering) {
                if (activeSince == null) {
                    activeSince = event
                    entryCount++
                }
            } else {
                exitCount++
                val start = activeSince ?: continue
                totalDurationMs += (event.timestamp - start.timestamp).coerceAtLeast(0L)
                val startBattery = start.batteryLevel
                val endBattery = event.batteryLevel
                if (startBattery != null && endBattery != null) {
                    batteryDrainPercent += (startBattery - endBattery).coerceAtLeast(0)
                    hasBatterySample = true
                }
                activeSince = null
            }
        }

        activeSince?.let { start ->
            totalDurationMs += (nowMs - start.timestamp).coerceAtLeast(0L)
        }

        return DozeAnalyticsSummary(
            totalDurationMs = totalDurationMs,
            idleEntryCount = entryCount,
            idleExitCount = exitCount,
            batteryDrainPercent = batteryDrainPercent.takeIf { hasBatterySample }
        )
    }

    private fun parseEvent(record: String): Event? {
        val parts = record.split(',', limit = 3)
        if (parts.size != 3) return null
        val timestamp = parts[0].toLongOrNull()?.takeIf { it >= 0L } ?: return null
        val entering = when (parts[2]) {
            "ENTER" -> true
            "EXIT" -> false
            else -> return null
        }
        val batteryLevel = parts[1].toFloatOrNull()
            ?.takeIf { it in 1f..100f }
            ?.toInt()
        return Event(timestamp, batteryLevel, entering)
    }
}
