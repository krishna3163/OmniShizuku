package moe.shizuku.manager.labs.localvpn

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.localVpnDataStore by preferencesDataStore(name = "local_vpn_lab_prefs")

class LocalVpnRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val configFlow: Flow<LocalVpnConfig> = context.localVpnDataStore.data.map { prefs ->
        val raw = prefs[KEY_CONFIG] ?: return@map LocalVpnConfig()
        runCatching {
            migrateIfNeeded(json.decodeFromString<LocalVpnConfig>(raw))
        }.getOrElse { LocalVpnConfig() }
    }

    suspend fun loadConfig(): LocalVpnConfig = configFlow.first()

    suspend fun saveConfig(config: LocalVpnConfig) {
        val sanitized = config.copy(
            mtu = config.mtu.coerceIn(MIN_MTU, MAX_MTU),
            dnsCacheMaxEntries = config.dnsCacheMaxEntries.coerceIn(32, 2048),
            queryLogMaxEntries = config.queryLogMaxEntries.coerceIn(20, 500)
        )
        context.localVpnDataStore.edit { prefs ->
            prefs[KEY_CONFIG] = json.encodeToString(sanitized)
        }
    }

    suspend fun updateConfig(transform: (LocalVpnConfig) -> LocalVpnConfig): LocalVpnConfig {
        val current = loadConfig()
        val next = transform(current)
        saveConfig(next)
        return next
    }

    suspend fun resetRouting(): LocalVpnConfig = updateConfig {
        it.copy(appRouting = AppRoutingConfig())
    }

    suspend fun resetAll() {
        context.localVpnDataStore.edit { prefs ->
            prefs.remove(KEY_CONFIG)
            prefs.remove(KEY_PREVIOUS_PROFILE)
        }
    }

    suspend fun savePreviousProfileSnapshot(config: LocalVpnConfig) {
        context.localVpnDataStore.edit { prefs ->
            prefs[KEY_PREVIOUS_PROFILE] = json.encodeToString(config)
        }
    }

    suspend fun restorePreviousProfile(): LocalVpnConfig? {
        val prefs = context.localVpnDataStore.data.first()
        val raw = prefs[KEY_PREVIOUS_PROFILE] ?: return null
        val prev = runCatching { json.decodeFromString<LocalVpnConfig>(raw) }.getOrNull() ?: return null
        saveConfig(prev)
        return prev
    }

    private fun migrateIfNeeded(config: LocalVpnConfig): LocalVpnConfig {
        return config.copy(schemaVersion = CURRENT_SCHEMA_VERSION)
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val MIN_MTU = 1280
        const val MAX_MTU = 1500
        private val KEY_CONFIG = stringPreferencesKey("local_vpn_config_json")
        private val KEY_PREVIOUS_PROFILE = stringPreferencesKey("local_vpn_previous_profile_json")

        val BUILT_IN_PROFILES: List<NetworkProfile> = listOf(
            NetworkProfile(
                id = NetworkProfileId.BALANCED,
                dnsMode = DnsMode.DOH,
                dnsEndpointId = "cloudflare",
                enabledCategories = setOf(BlockCategory.ADS, BlockCategory.TRACKERS),
                dnsCacheEnabled = true,
                dnsCacheMaxEntries = 512,
                failOpen = true,
                ipv6Enabled = true,
                mtu = 1500
            ),
            NetworkProfile(
                id = NetworkProfileId.PRIVACY,
                dnsMode = DnsMode.DOH,
                dnsEndpointId = "quad9",
                enabledCategories = setOf(
                    BlockCategory.ADS,
                    BlockCategory.TRACKERS,
                    BlockCategory.ANALYTICS,
                    BlockCategory.MALWARE
                ),
                dnsCacheEnabled = true,
                dnsCacheMaxEntries = 512,
                failOpen = true,
                ipv6Enabled = true,
                mtu = 1400
            ),
            NetworkProfile(
                id = NetworkProfileId.LOW_DATA,
                dnsMode = DnsMode.DOH,
                dnsEndpointId = "adguard",
                enabledCategories = setOf(BlockCategory.ADS, BlockCategory.TRACKERS, BlockCategory.ANALYTICS),
                dnsCacheEnabled = true,
                dnsCacheMaxEntries = 1024,
                failOpen = true,
                ipv6Enabled = true,
                mtu = 1400
            ),
            NetworkProfile(
                id = NetworkProfileId.MINIMAL_FILTERING,
                dnsMode = DnsMode.AUTOMATIC,
                dnsEndpointId = "quad9",
                enabledCategories = setOf(BlockCategory.MALWARE),
                dnsCacheEnabled = true,
                dnsCacheMaxEntries = 256,
                failOpen = true,
                ipv6Enabled = true,
                mtu = 1500
            )
        )

        fun applyProfile(current: LocalVpnConfig, profile: NetworkProfile): LocalVpnConfig =
            current.copy(
                activeProfileId = profile.id,
                dnsMode = profile.dnsMode,
                selectedEndpointId = profile.dnsEndpointId,
                enabledCategories = profile.enabledCategories,
                dnsCacheEnabled = profile.dnsCacheEnabled,
                dnsCacheMaxEntries = profile.dnsCacheMaxEntries,
                failOpen = profile.failOpen,
                ipv6Enabled = profile.ipv6Enabled,
                mtu = profile.mtu
            )

        fun computeProfileDiff(current: LocalVpnConfig, target: NetworkProfile): List<ProfileDiffItem> {
            val diffs = mutableListOf<ProfileDiffItem>()
            if (current.dnsMode != target.dnsMode) {
                diffs += ProfileDiffItem("DNS Mode", current.dnsMode.label, target.dnsMode.label)
            }
            if (current.selectedEndpointId != target.dnsEndpointId) {
                diffs += ProfileDiffItem("DNS Resolver", current.selectedEndpointId, target.dnsEndpointId)
            }
            if (current.enabledCategories != target.enabledCategories) {
                val before = current.enabledCategories.joinToString(", ") { it.label }.ifBlank { "None" }
                val after = target.enabledCategories.joinToString(", ") { it.label }.ifBlank { "None" }
                diffs += ProfileDiffItem("Block Categories", before, after)
            }
            if (current.dnsCacheEnabled != target.dnsCacheEnabled) {
                diffs += ProfileDiffItem("DNS Cache", onOff(current.dnsCacheEnabled), onOff(target.dnsCacheEnabled))
            }
            if (current.dnsCacheMaxEntries != target.dnsCacheMaxEntries) {
                diffs += ProfileDiffItem("Cache Size", "${current.dnsCacheMaxEntries}", "${target.dnsCacheMaxEntries}")
            }
            if (current.failOpen != target.failOpen) {
                diffs += ProfileDiffItem("Fail-Open", onOff(current.failOpen), onOff(target.failOpen))
            }
            if (current.ipv6Enabled != target.ipv6Enabled) {
                diffs += ProfileDiffItem("IPv6 DNS Routing", onOff(current.ipv6Enabled), onOff(target.ipv6Enabled))
            }
            if (current.mtu != target.mtu) {
                diffs += ProfileDiffItem("TUN MTU", "${current.mtu}", "${target.mtu}")
            }
            return diffs
        }

        private fun onOff(v: Boolean): String = if (v) "On" else "Off"
    }
}
