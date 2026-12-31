// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.manage

import java.util.concurrent.ConcurrentHashMap

/**
 * Grant modes modeled after monotonic lease authorization.
 * - Always allow: persistent grant managed by Shizuku's existing permission store.
 * - Allow once: single-use authorization lease.
 * - Allow for 5 minutes / Custom expiry: bounded monotonic lease bound to the kernel boot ID.
 * - Deny: no lease created; any active lease is revoked.
 */
enum class TimedGrantOption(val defaultDurationMs: Long?) {
    ALWAYS_ALLOW(null),
    ALLOW_ONCE(null),
    ALLOW_FIVE_MINUTES(5 * 60 * 1000L),
    CUSTOM_EXPIRY(null),
    DENY(0L)
}

data class TimedGrantLease(
    val uid: Int,
    val packageName: String,
    val option: TimedGrantOption,
    val grantedAtElapsedMs: Long,
    val expiresAtElapsedMs: Long,
    val bootId: String,
    val remainingUses: Int = Int.MAX_VALUE
) {
    fun isExpired(currentElapsedMs: Long, currentBootId: String): Boolean {
        if (bootId.isBlank() || bootId != currentBootId) return true
        // Protect against unexpected backward elapsed counter resets
        if (currentElapsedMs < grantedAtElapsedMs) return true
        return currentElapsedMs >= expiresAtElapsedMs || remainingUses <= 0
    }
}

/**
 * Thread-safe monotonic timed-grant registry.
 * Enforces expiry via monotonic [elapsedRealtimeMs] and binds every lease to the kernel boot ID
 * so rebooting or rolling back wall-clock time can never extend an expired grant.
 */
class TimedGrantsManager(
    private val elapsedRealtimeMs: () -> Long,
    private val bootIdProvider: () -> String,
    private val maxActiveLeases: Int = DEFAULT_MAX_ACTIVE_LEASES
) {
    private val leases = ConcurrentHashMap<Int, TimedGrantLease>()

    fun grant(
        uid: Int,
        packageName: String,
        option: TimedGrantOption,
        customDurationMs: Long? = null
    ): TimedGrantLease? {
        pruneExpired()
        if (option == TimedGrantOption.DENY) {
            leases.remove(uid)
            return null
        }
        if (option == TimedGrantOption.ALWAYS_ALLOW) {
            leases.remove(uid)
            return null
        }
        val durationMs = when (option) {
            TimedGrantOption.ALLOW_FIVE_MINUTES -> option.defaultDurationMs ?: (5 * 60_000L)
            TimedGrantOption.CUSTOM_EXPIRY -> (customDurationMs ?: 0L).coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
            TimedGrantOption.ALLOW_ONCE -> ALLOW_ONCE_MAX_WINDOW_MS
            else -> return null
        }
        if (leases.size >= maxActiveLeases && !leases.containsKey(uid)) {
            return null
        }
        val now = elapsedRealtimeMs()
        val lease = TimedGrantLease(
            uid = uid,
            packageName = packageName,
            option = option,
            grantedAtElapsedMs = now,
            expiresAtElapsedMs = now + durationMs,
            bootId = bootIdProvider(),
            remainingUses = if (option == TimedGrantOption.ALLOW_ONCE) 1 else Int.MAX_VALUE
        )
        leases[uid] = lease
        return lease
    }

    /**
     * Checks and consumes (for ALLOW_ONCE) a timed grant for [uid].
     * Returns true ONLY when a valid, unexpired lease matches the current kernel boot ID.
     */
    fun authorize(uid: Int): Boolean {
        val now = elapsedRealtimeMs()
        val bootId = bootIdProvider()
        val existing = leases[uid] ?: return false
        if (existing.isExpired(now, bootId)) {
            leases.remove(uid, existing)
            return false
        }
        if (existing.option == TimedGrantOption.ALLOW_ONCE) {
            leases.remove(uid, existing)
        }
        return true
    }

    fun revoke(uid: Int) {
        leases.remove(uid)
    }

    fun activeLeases(): List<TimedGrantLease> {
        pruneExpired()
        return leases.values.toList()
    }

    fun pruneExpired() {
        val now = elapsedRealtimeMs()
        val bootId = bootIdProvider()
        leases.entries.removeIf { it.value.isExpired(now, bootId) }
    }

    companion object {
        const val MIN_DURATION_MS = 30_000L
        const val MAX_DURATION_MS = 24 * 60 * 60 * 1000L
        const val ALLOW_ONCE_MAX_WINDOW_MS = 5 * 60 * 1000L
        const val DEFAULT_MAX_ACTIVE_LEASES = 64
    }
}
