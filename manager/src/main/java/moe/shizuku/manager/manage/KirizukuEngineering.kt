// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.manage

/**
 * Safe loopback ADB endpoint validation and bounded retry state inspired by Kirizuku's
 * LoopbackPortSearch. Never hardcodes a single port or toggles debugging settings repeatedly.
 */
object LoopbackAdbDiscovery {
    private val ALLOWED_HOSTS = setOf("127.0.0.1", "localhost")
    private const val MIN_PORT = 1024
    private const val MAX_PORT = 65535

    fun isValidLoopbackEndpoint(host: String, port: Int): Boolean =
        host.trim().lowercase() in ALLOWED_HOSTS && port in MIN_PORT..MAX_PORT

    fun parsePort(raw: String?): Int? {
        val value = raw?.trim()?.toIntOrNull() ?: return null
        return value.takeIf { it in MIN_PORT..MAX_PORT }
    }

    fun nextBackoffMs(attempt: Int, baseMs: Long = 1_000L, maxMs: Long = 30_000L): Long {
        if (attempt <= 0) return baseMs
        val shift = attempt.coerceAtMost(6)
        return (baseMs * (1L shl shift)).coerceAtMost(maxMs)
    }
}

enum class ServerUpgradeDecision {
    UP_TO_DATE,
    UPGRADE_SAFE,
    WAIT_FOR_INSTALL,
    FALLBACK_KEEP_CURRENT
}

/**
 * Safe online server-upgrade decision helper inspired by Kirizuku's ServerUpgrade.
 * Never kills a working server unless installed APK and running server mismatch AND the new
 * artifact hash has been verified.
 */
object ServerUpgradeVerifier {
    fun decide(
        runningServerVersion: Int,
        installedApkVersion: Int,
        runningServerSha256: String?,
        expectedApkSha256: String?,
        packageUpdateInProgress: Boolean
    ): ServerUpgradeDecision {
        if (packageUpdateInProgress) return ServerUpgradeDecision.WAIT_FOR_INSTALL
        if (expectedApkSha256.isNullOrBlank()) return ServerUpgradeDecision.FALLBACK_KEEP_CURRENT
        val versionMismatch = runningServerVersion != installedApkVersion
        val hashMismatch = !runningServerSha256.isNullOrBlank() && runningServerSha256 != expectedApkSha256
        return when {
            !versionMismatch && !hashMismatch -> ServerUpgradeDecision.UP_TO_DATE
            versionMismatch && !runningServerSha256.isNullOrBlank() -> ServerUpgradeDecision.UPGRADE_SAFE
            hashMismatch -> ServerUpgradeDecision.UPGRADE_SAFE
            else -> ServerUpgradeDecision.FALLBACK_KEEP_CURRENT
        }
    }
}
