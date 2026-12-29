package moe.shizuku.manager.labs.toolkit.network

/**
 * Result of a single local DNS resolution check.
 */
data class DnsLookupResult(
    val host: String,
    val addresses: List<String>,
    val latencyMs: Long
)

/**
 * Result of a single authorized TCP connect reachability check.
 */
data class TcpPortCheckResult(
    val host: String,
    val port: Int,
    val reachable: Boolean,
    val latencyMs: Long,
    val detail: String
)

/**
 * Bounded snapshot of an mDNS service discovered via Android [android.net.nsd.NsdManager].
 */
data class LanServiceRecord(
    val serviceName: String,
    val serviceType: String
)

/**
 * UI-observable state for clean-room DNS, TCP reachability, and mDNS discovery.
 */
data class NetworkToolkitState(
    val isBusy: Boolean = false,
    val isDiscovering: Boolean = false,
    val dnsResult: DnsLookupResult? = null,
    val portResult: TcpPortCheckResult? = null,
    val discoveredServices: List<LanServiceRecord> = emptyList(),
    val activeServiceType: String = DEFAULT_SERVICE_TYPE,
    val statusMessage: String = "Ready",
    val errorMessage: String? = null
) {
    companion object {
        const val DEFAULT_SERVICE_TYPE = "_http._tcp."
        val SERVICE_TYPES: List<String> = listOf(
            "_http._tcp.",
            "_ipp._tcp.",
            "_ssh._tcp.",
            "_services._dns-sd._udp."
        )
    }
}
