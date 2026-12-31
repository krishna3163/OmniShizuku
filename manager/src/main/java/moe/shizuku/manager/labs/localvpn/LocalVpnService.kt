package moe.shizuku.manager.labs.localvpn

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

object LocalVpnStateHolder {
    private val _state = MutableStateFlow(LocalVpnRuntimeState())
    val state: StateFlow<LocalVpnRuntimeState> = _state.asStateFlow()

    internal fun update(transform: (LocalVpnRuntimeState) -> LocalVpnRuntimeState) { _state.update(transform) }
    internal fun resetToDisconnected(error: String? = null) {
        _state.update { it.copy(tunnelState = if (error != null) TunnelState.ERROR else TunnelState.DISCONNECTED, connectedSinceMs = null, encryptedDnsVerified = false, fallbackActive = false, lastError = error) }
    }
    fun clearQueryLog() { _state.update { it.copy(queryLog = emptyList()) } }
}

class LocalVpnService : VpnService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repository: LocalVpnRepository
    private lateinit var blocklistRepository: LocalVpnBlocklistRepository
    private lateinit var resolver: LocalVpnDnsResolver
    private var tunInterface: ParcelFileDescriptor? = null
    private var engine: LocalVpnEngine? = null
    private var metricsJob: Job? = null
    private var reconnectJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val reconnectAttempt = AtomicInteger(0)
    @Volatile private var currentConfig: LocalVpnConfig = LocalVpnConfig()

    override fun onCreate() {
        super.onCreate()
        repository = LocalVpnRepository(applicationContext)
        blocklistRepository = LocalVpnBlocklistRepository(applicationContext)
        resolver = LocalVpnDnsResolver(protectDatagram = { protect(it) }, protectSocket = { protect(it) })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = when (intent?.action) {
        ACTION_STOP -> { stopTunnel(true); START_NOT_STICKY }
        ACTION_PAUSE -> { engine?.setPaused(true); LocalVpnStateHolder.update { it.copy(tunnelState = TunnelStateMachine.transition(it.tunnelState, TunnelState.PAUSED)) }; LocalVpnNotification.update(this, LocalVpnStateHolder.state.value); START_STICKY }
        ACTION_RESUME -> { engine?.setPaused(false); LocalVpnStateHolder.update { it.copy(tunnelState = TunnelStateMachine.transition(it.tunnelState, TunnelState.CONNECTED)) }; LocalVpnNotification.update(this, LocalVpnStateHolder.state.value); START_STICKY }
        ACTION_RELOAD_CONFIG -> { serviceScope.launch { reloadConfig() }; START_STICKY }
        ACTION_START, null -> { startForegroundCompat(); serviceScope.launch { startTunnel() }; START_STICKY }
        else -> START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        val notification = LocalVpnNotification.build(this, LocalVpnStateHolder.state.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(LocalVpnNotification.NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(LocalVpnNotification.NOTIFICATION_ID, notification)
        }
    }

    private suspend fun startTunnel() {
        if (prepare(this) != null) {
            LocalVpnStateHolder.update { it.copy(tunnelState = TunnelState.PERMISSION_REQUIRED, lastError = "Android VPN permission is required. Please approve the system consent dialog.") }
            stopSelfSafely(); return
        }
        LocalVpnStateHolder.update { it.copy(tunnelState = TunnelState.PREPARING, lastError = null) }
        val config = repository.loadConfig()
        currentConfig = config
        val policy = buildPolicyEngine(config)
        val systemDns = LocalVpnDiagnostics.getSystemDnsServers(this)
        LocalVpnStateHolder.update { it.copy(tunnelState = TunnelState.CONNECTING, activeDnsLabel = LocalVpnDnsResolver.resolveEndpoint(config).name) }

        val established = runCatching { buildAndEstablishTun(config) }.getOrElse { err ->
            LocalVpnStateHolder.resetToDisconnected("Failed to create TUN interface: ${err.message}")
            stopSelfSafely(); return
        } ?: run {
            LocalVpnStateHolder.resetToDisconnected("Android refused to establish the local VPN interface.")
            stopSelfSafely(); return
        }

        closeTunAndEngine()
        tunInterface = established
        val dnsEngine = DnsTunnelPacketEngine(resolver, config, policy) { logEntry, encryptedVerified, fallbackActive ->
            LocalVpnStateHolder.update { cur ->
                val nextLog = if (logEntry != null && currentConfig.queryLogEnabled) (listOf(logEntry) + cur.queryLog).take(currentConfig.queryLogMaxEntries) else cur.queryLog
                cur.copy(encryptedDnsVerified = encryptedVerified, fallbackActive = fallbackActive, queryLog = nextLog, lastDnsLatencyMs = logEntry?.latencyMs ?: cur.lastDnsLatencyMs)
            }
        }
        dnsEngine.updateConfig(config, policy, systemDns)
        dnsEngine.start(established.fileDescriptor)
        engine = dnsEngine
        reconnectAttempt.set(0)
        registerNetworkCallback()
        startMetricsLoop()
        LocalVpnStateHolder.update { it.copy(tunnelState = TunnelState.CONNECTED, engineCapability = dnsEngine.capability, connectedSinceMs = System.currentTimeMillis(), lastError = null, activeDnsLabel = LocalVpnDnsResolver.resolveEndpoint(config).name) }
        LocalVpnNotification.update(this, LocalVpnStateHolder.state.value)
    }

    private fun buildAndEstablishTun(config: LocalVpnConfig): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession("OmniShizuku Local VPN Lab")
            .setMtu(config.mtu.coerceIn(LocalVpnRepository.MIN_MTU, LocalVpnRepository.MAX_MTU))
            .addAddress(DnsTunnelPacketEngine.VIRTUAL_TUN_IPV4, 32)
            .addDnsServer(DnsTunnelPacketEngine.VIRTUAL_DNS_IPV4)
            .addRoute(DnsTunnelPacketEngine.VIRTUAL_DNS_IPV4, 32)
        if (config.ipv6Enabled) {
            runCatching { builder.addAddress(DnsTunnelPacketEngine.VIRTUAL_TUN_IPV6, 128).addDnsServer(DnsTunnelPacketEngine.VIRTUAL_DNS_IPV6).addRoute(DnsTunnelPacketEngine.VIRTUAL_DNS_IPV6, 128) }
        }
        when (config.appRouting.mode) {
            AppRoutingMode.INCLUDE_SELECTED -> {
                val installed = installedPackageSet()
                config.appRouting.includedPackages.filter { it in installed && it != packageName }.forEach { runCatching { builder.addAllowedApplication(it) } }
            }
            AppRoutingMode.EXCLUDE_SELECTED -> {
                val installed = installedPackageSet()
                config.appRouting.excludedPackages.filter { it in installed }.forEach { runCatching { builder.addDisallowedApplication(it) } }
                runCatching { builder.addDisallowedApplication(packageName) }
            }
            AppRoutingMode.ALL_APPS -> runCatching { builder.addDisallowedApplication(packageName) }
        }
        return builder.establish()
    }

    private fun installedPackageSet(): Set<String> = runCatching {
        packageManager.getInstalledApplications(PackageManager.GET_META_DATA).mapTo(HashSet()) { it.packageName }
    }.getOrDefault(emptySet())

    private fun buildPolicyEngine(config: LocalVpnConfig): LocalVpnPolicyEngine =
        LocalVpnPolicyEngine(config.userRules, config.enabledCategories, blocklistRepository.loadCategoryDomains(config.enabledCategories))

    private suspend fun reloadConfig() {
        val config = repository.loadConfig()
        currentConfig = config
        engine?.updateConfig(config, buildPolicyEngine(config), LocalVpnDiagnostics.getSystemDnsServers(this))
        LocalVpnStateHolder.update { it.copy(activeDnsLabel = LocalVpnDnsResolver.resolveEndpoint(config).name) }
        LocalVpnNotification.update(this, LocalVpnStateHolder.state.value)
    }

    private fun registerNetworkCallback() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        unregisterNetworkCallback()
        val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                recordHandover("Network available")
                serviceScope.launch {
                    engine?.updateConfig(currentConfig, buildPolicyEngine(currentConfig), LocalVpnDiagnostics.getSystemDnsServers(this@LocalVpnService))
                    reconnectAttempt.set(0)
                    LocalVpnStateHolder.update { if (it.tunnelState == TunnelState.RECONNECTING) it.copy(tunnelState = TunnelState.CONNECTED) else it }
                    LocalVpnNotification.update(this@LocalVpnService, LocalVpnStateHolder.state.value)
                }
            }
            override fun onLost(network: Network) {
                recordHandover("Network lost")
                if (currentConfig.autoReconnect && LocalVpnStateHolder.state.value.tunnelState.isActive) scheduleBoundedReconnect()
            }
        }
        networkCallback = cb
        runCatching { cm.registerNetworkCallback(request, cb) }
    }

    private fun unregisterNetworkCallback() {
        val cb = networkCallback ?: return
        runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) }
        networkCallback = null
    }

    private fun recordHandover(event: String) {
        val transport = LocalVpnDiagnostics.activeTransportLabel(this)
        LocalVpnStateHolder.update { it.copy(handovers = (it.handovers + NetworkHandoverEvent(System.currentTimeMillis(), event, transport)).takeLast(32)) }
    }

    private fun scheduleBoundedReconnect() {
        reconnectJob?.cancel()
        val attempt = reconnectAttempt.incrementAndGet()
        if (attempt > MAX_RECONNECT_ATTEMPTS) { recordHandover("Reconnect limit reached ($MAX_RECONNECT_ATTEMPTS)"); return }
        val backoffMs = (1000L shl (attempt - 1)).coerceAtMost(16_000L)
        LocalVpnStateHolder.update { it.copy(tunnelState = TunnelState.RECONNECTING) }
        reconnectJob = serviceScope.launch {
            delay(backoffMs)
            engine?.updateConfig(currentConfig, buildPolicyEngine(currentConfig), LocalVpnDiagnostics.getSystemDnsServers(this@LocalVpnService))
        }
    }

    private fun startMetricsLoop() {
        metricsJob?.cancel()
        metricsJob = serviceScope.launch {
            while (engine != null) {
                engine?.snapshotCounters()?.let { snap ->
                    LocalVpnStateHolder.update { it.copy(counters = snap) }
                    LocalVpnNotification.update(this@LocalVpnService, LocalVpnStateHolder.state.value)
                }
                delay(2000L)
            }
        }
    }

    private fun stopTunnel(userRequested: Boolean) {
        LocalVpnStateHolder.update { it.copy(tunnelState = TunnelState.STOPPING) }
        reconnectJob?.cancel(); metricsJob?.cancel(); unregisterNetworkCallback(); closeTunAndEngine()
        LocalVpnStateHolder.resetToDisconnected(if (userRequested) null else "VPN session revoked by Android.")
        stopSelfSafely()
    }

    private fun closeTunAndEngine() {
        runCatching { engine?.stop() }; engine = null
        runCatching { tunInterface?.close() }; tunInterface = null
    }

    private fun stopSelfSafely() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
        else @Suppress("DEPRECATION") stopForeground(true)
        stopSelf()
    }

    override fun onRevoke() { stopTunnel(false); super.onRevoke() }

    override fun onDestroy() {
        reconnectJob?.cancel(); metricsJob?.cancel(); unregisterNetworkCallback(); closeTunAndEngine(); serviceScope.cancel()
        if (LocalVpnStateHolder.state.value.tunnelState.isActive) LocalVpnStateHolder.resetToDisconnected()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "moe.shizuku.manager.labs.localvpn.ACTION_START"
        const val ACTION_STOP = "moe.shizuku.manager.labs.localvpn.ACTION_STOP"
        const val ACTION_PAUSE = "moe.shizuku.manager.labs.localvpn.ACTION_PAUSE"
        const val ACTION_RESUME = "moe.shizuku.manager.labs.localvpn.ACTION_RESUME"
        const val ACTION_RELOAD_CONFIG = "moe.shizuku.manager.labs.localvpn.ACTION_RELOAD_CONFIG"
        private const val MAX_RECONNECT_ATTEMPTS = 5

        fun start(context: Context) {
            val intent = Intent(context, LocalVpnService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent) else context.startService(intent)
        }
        fun stop(context: Context) { context.startService(Intent(context, LocalVpnService::class.java).apply { action = ACTION_STOP }) }
        fun pause(context: Context) { context.startService(Intent(context, LocalVpnService::class.java).apply { action = ACTION_PAUSE }) }
        fun resume(context: Context) { context.startService(Intent(context, LocalVpnService::class.java).apply { action = ACTION_RESUME }) }
        fun reloadConfig(context: Context) {
            if (!LocalVpnStateHolder.state.value.tunnelState.isActive) return
            context.startService(Intent(context, LocalVpnService::class.java).apply { action = ACTION_RELOAD_CONFIG })
        }
    }
}
