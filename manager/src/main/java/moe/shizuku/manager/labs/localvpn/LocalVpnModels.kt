package moe.shizuku.manager.labs.localvpn

import kotlinx.serialization.Serializable

/**
 * Explicit lifecycle states for the on-device Local VPN service.
 */
@Serializable
enum class TunnelState(val label: String, val isActive: Boolean) {
    DISCONNECTED("Disconnected", false),
    PERMISSION_REQUIRED("Permission Required", false),
    PREPARING("Preparing", false),
    CONNECTING("Connecting", false),
    CONNECTED("Connected", true),
    PAUSED("Filtering Paused", true),
    RECONNECTING("Reconnecting", true),
    STOPPING("Stopping", false),
    ERROR("Error", false)
}

/**
 * Deterministic tunnel state transition validator.
 */
object TunnelStateMachine {
    private val validTransitions: Map<TunnelState, Set<TunnelState>> = mapOf(
        TunnelState.DISCONNECTED to setOf(
            TunnelState.PERMISSION_REQUIRED,
            TunnelState.PREPARING,
            TunnelState.CONNECTING,
            TunnelState.DISCONNECTED,
            TunnelState.ERROR
        ),
        TunnelState.PERMISSION_REQUIRED to setOf(
            TunnelState.DISCONNECTED,
            TunnelState.PREPARING,
            TunnelState.CONNECTING,
            TunnelState.ERROR
        ),
        TunnelState.PREPARING to setOf(
            TunnelState.CONNECTING,
            TunnelState.PERMISSION_REQUIRED,
            TunnelState.STOPPING,
            TunnelState.DISCONNECTED,
            TunnelState.ERROR
        ),
        TunnelState.CONNECTING to setOf(
            TunnelState.CONNECTED,
            TunnelState.RECONNECTING,
            TunnelState.STOPPING,
            TunnelState.DISCONNECTED,
            TunnelState.PERMISSION_REQUIRED,
            TunnelState.ERROR
        ),
        TunnelState.CONNECTED to setOf(
            TunnelState.PAUSED,
            TunnelState.RECONNECTING,
            TunnelState.STOPPING,
            TunnelState.DISCONNECTED,
            TunnelState.PERMISSION_REQUIRED,
            TunnelState.ERROR
        ),
        TunnelState.PAUSED to setOf(
            TunnelState.CONNECTED,
            TunnelState.RECONNECTING,
            TunnelState.STOPPING,
            TunnelState.DISCONNECTED,
            TunnelState.PERMISSION_REQUIRED,
            TunnelState.ERROR
        ),
        TunnelState.RECONNECTING to setOf(
            TunnelState.CONNECTED,
            TunnelState.PAUSED,
            TunnelState.STOPPING,
            TunnelState.DISCONNECTED,
            TunnelState.PERMISSION_REQUIRED,
            TunnelState.ERROR
        ),
        TunnelState.STOPPING to setOf(
            TunnelState.DISCONNECTED,
            TunnelState.ERROR
        ),
        TunnelState.ERROR to setOf(
            TunnelState.DISCONNECTED,
            TunnelState.PERMISSION_REQUIRED,
            TunnelState.PREPARING,
            TunnelState.CONNECTING,
            TunnelState.STOPPING
        )
    )

    fun canTransition(from: TunnelState, to: TunnelState): Boolean {
        if (from == to) return true
        return validTransitions[from]?.contains(to) == true
    }

    fun transition(from: TunnelState, to: TunnelState): TunnelState {
        return if (canTransition(from, to)) to else from
    }
}

/**
 * Explicitly distinguishes what the active packet engine actually performs.
 */
@Serializable
enum class PacketEngineCapability(val label: String, val summary: String) {
    DNS_INTERCEPTION_ONLY(
        label = "DNS-only Local Tunnel",
        summary = "Intercepts and filters DNS queries on-device. Non-DNS TCP/UDP traffic stays directly routed by Android."
    ),
    FULL_TCP_UDP_FORWARDING(
        label = "Full Local Tunnel",
        summary = "Routes both DNS and TCP/UDP traffic through the local packet engine."
    )
}

@Serializable
enum class DnsMode(val label: String, val description: String, val encryptedTransport: Boolean) {
    SYSTEM_DEFAULT("System Default", "Use the active network's default DNS resolvers.", false),
    AUTOMATIC("Automatic", "Prefer verified encrypted DNS with safe fallback.", true),
    CUSTOM("Custom DNS", "Use user-specified DNS resolver IP addresses.", false),
    DOH("DNS-over-HTTPS", "Encrypted DNS over HTTPS (RFC 8484) with TLS verification.", true),
    DOT("DNS-over-TLS", "Encrypted DNS over TLS on port 853 (RFC 7858) with certificate verification.", true)
}

@Serializable
data class DnsEndpoint(
    val id: String,
    val name: String,
    val hostname: String = "",
    val ipv4: String = "",
    val ipv6: String = "",
    val dohUrl: String = "",
    val dotPort: Int = 853,
    val supportsDoh: Boolean = dohUrl.isNotBlank(),
    val supportsDot: Boolean = hostname.isNotBlank(),
    val providerNote: String = ""
)

@Serializable
data class DnsHealthResult(
    val endpointLabel: String,
    val mode: DnsMode,
    val reachable: Boolean,
    val encryptedVerified: Boolean,
    val latencyMs: Long? = null,
    val error: String? = null,
    val checkedAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class DnsQueryLogEntry(
    val timestampMs: Long,
    val domain: String,
    val queryType: String,
    val decision: PolicyAction,
    val reason: String,
    val latencyMs: Long? = null,
    val fromCache: Boolean = false
)

@Serializable
enum class BlockCategory(val label: String, val description: String) {
    ADS("Ads", "Known advertising domains and ad-delivery networks."),
    TRACKERS("Trackers", "Cross-app tracking, telemetry, and profiling domains."),
    ANALYTICS("Analytics", "Usage analytics and crash-reporting beacons."),
    MALWARE("Malware & Phishing", "Known malicious or phishing domains from attributed lists.")
}

@Serializable
enum class DomainRuleType(val label: String) {
    ALLOW("Allow"),
    BLOCK("Block"),
    TEMP_ALLOW("Temporary Allow"),
    TEMP_BLOCK("Temporary Block")
}

@Serializable
data class DomainRule(
    val id: String,
    val pattern: String,
    val type: DomainRuleType,
    val category: BlockCategory? = null,
    val source: String = "user",
    val note: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val expiresAtMs: Long? = null
) {
    fun isExpired(nowMs: Long): Boolean = expiresAtMs != null && nowMs >= expiresAtMs
}

@Serializable
enum class PolicyAction {
    ALLOW,
    BLOCK
}

@Serializable
data class PolicyDecision(
    val action: PolicyAction,
    val reason: String,
    val matchedPattern: String? = null,
    val source: String = "default",
    val category: BlockCategory? = null
)

data class PolicyConflict(
    val pattern: String,
    val description: String
)

@Serializable
data class BlocklistSource(
    val id: String,
    val name: String,
    val category: BlockCategory,
    val url: String,
    val attribution: String,
    val licence: String,
    val enabled: Boolean = true,
    val domainCount: Int = 0,
    val lastUpdatedMs: Long = 0L,
    val hasRollback: Boolean = false,
    val lastError: String? = null
)

@Serializable
enum class AppRoutingMode(val label: String, val explanation: String) {
    ALL_APPS(
        "All Apps",
        "All apps send DNS queries through Local VPN (except critical system bypass if needed)."
    ),
    INCLUDE_SELECTED(
        "Include Selected",
        "Android allowed-app mode: ONLY selected apps use Local VPN. Mutually exclusive with Exclude mode."
    ),
    EXCLUDE_SELECTED(
        "Exclude Selected",
        "Android disallowed-app mode: all apps use Local VPN EXCEPT selected apps. Mutually exclusive with Include mode."
    )
}

@Serializable
data class AppRoutingConfig(
    val mode: AppRoutingMode = AppRoutingMode.ALL_APPS,
    val includedPackages: Set<String> = emptySet(),
    val excludedPackages: Set<String> = emptySet()
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean,
    val isCriticalSystem: Boolean = false,
    val isInstalled: Boolean = true
)

@Serializable
enum class NetworkProfileId(val label: String, val description: String) {
    BALANCED("Balanced", "Verified encrypted DNS with Ads and Trackers blocking, fail-open default."),
    PRIVACY("Privacy", "Strict Ads, Trackers, Analytics, and Malware filtering with verified DoH."),
    LOW_DATA("Low Data", "Aggressive ad/tracker filtering and extended DNS cache TTL to reduce lookups."),
    MINIMAL_FILTERING("Minimal Filtering", "Encrypted DNS only with malware protection; ads and analytics allowed."),
    CUSTOM("Custom", "User-customized configuration.")
}

@Serializable
data class NetworkProfile(
    val id: NetworkProfileId,
    val dnsMode: DnsMode,
    val dnsEndpointId: String,
    val enabledCategories: Set<BlockCategory>,
    val dnsCacheEnabled: Boolean = true,
    val dnsCacheMaxEntries: Int = 512,
    val failOpen: Boolean = true,
    val ipv6Enabled: Boolean = true,
    val mtu: Int = 1500
)

data class ProfileDiffItem(
    val setting: String,
    val beforeValue: String,
    val afterValue: String
)

@Serializable
data class LocalVpnConfig(
    val schemaVersion: Int = 1,
    val activeProfileId: NetworkProfileId = NetworkProfileId.BALANCED,
    val dnsMode: DnsMode = DnsMode.DOH,
    val selectedEndpointId: String = "cloudflare",
    val customDnsIpv4: String = "",
    val customDnsIpv6: String = "",
    val customDotHostname: String = "",
    val customDohUrl: String = "",
    val enabledCategories: Set<BlockCategory> = setOf(BlockCategory.ADS, BlockCategory.TRACKERS),
    val dnsCacheEnabled: Boolean = true,
    val dnsCacheMaxEntries: Int = 512,
    val queryLogEnabled: Boolean = false,
    val queryLogMaxEntries: Int = 100,
    val ipv6Enabled: Boolean = true,
    val failOpen: Boolean = true,
    val autoReconnect: Boolean = true,
    val bootAutoStart: Boolean = false,
    val mtu: Int = 1500,
    val appRouting: AppRoutingConfig = AppRoutingConfig(),
    val userRules: List<DomainRule> = emptyList(),
    val onboardingAccepted: Boolean = false
)

@Serializable
data class LocalVpnCounters(
    val dnsQueriesTotal: Long = 0L,
    val dnsQueriesBlocked: Long = 0L,
    val dnsQueriesAllowed: Long = 0L,
    val dnsCacheHits: Long = 0L,
    val dnsFailures: Long = 0L,
    val packetsIn: Long = 0L,
    val packetsOut: Long = 0L,
    val bytesIn: Long = 0L,
    val bytesOut: Long = 0L
)

@Serializable
data class NetworkHandoverEvent(
    val timestampMs: Long,
    val event: String,
    val transport: String
)

@Serializable
data class LocalVpnDiagnosticsSnapshot(
    val timestampMs: Long = System.currentTimeMillis(),
    val tunnelState: TunnelState = TunnelState.DISCONNECTED,
    val engineCapability: PacketEngineCapability = PacketEngineCapability.DNS_INTERCEPTION_ONLY,
    val networkTransport: String = "Unknown",
    val networkValidated: Boolean = false,
    val captivePortal: Boolean = false,
    val ipv4Available: Boolean = false,
    val ipv6Available: Boolean = false,
    val otherVpnActive: Boolean = false,
    val dnsMode: DnsMode = DnsMode.SYSTEM_DEFAULT,
    val dnsResolverLabel: String = "",
    val encryptedDnsVerified: Boolean = false,
    val fallbackActive: Boolean = false,
    val lastDnsLatencyMs: Long? = null,
    val mtu: Int = 1500,
    val uptimeMs: Long = 0L,
    val counters: LocalVpnCounters = LocalVpnCounters(),
    val recentHandovers: List<NetworkHandoverEvent> = emptyList()
)

data class LocalVpnRuntimeState(
    val tunnelState: TunnelState = TunnelState.DISCONNECTED,
    val engineCapability: PacketEngineCapability = PacketEngineCapability.DNS_INTERCEPTION_ONLY,
    val connectedSinceMs: Long? = null,
    val activeDnsLabel: String = "System Default",
    val encryptedDnsVerified: Boolean = false,
    val fallbackActive: Boolean = false,
    val lastDnsLatencyMs: Long? = null,
    val lastError: String? = null,
    val otherVpnActive: Boolean = false,
    val counters: LocalVpnCounters = LocalVpnCounters(),
    val handovers: List<NetworkHandoverEvent> = emptyList(),
    val queryLog: List<DnsQueryLogEntry> = emptyList()
)
