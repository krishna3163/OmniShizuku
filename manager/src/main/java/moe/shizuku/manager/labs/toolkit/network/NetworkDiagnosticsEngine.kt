package moe.shizuku.manager.labs.toolkit.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.UnknownHostException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Clean-room local network diagnostics engine using standard JDK sockets and [NsdManager].
 * Performs single-target authorized checks off the main thread with bounded memory.
 */
class NetworkDiagnosticsEngine(context: Context) {

    private val appContext = context.applicationContext
    private val nsdManager: NsdManager? =
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private val executor = Executors.newSingleThreadExecutor()
    private val checkInProgress = AtomicBoolean(false)
    private val servicesLock = Any()
    private val servicesMap = LinkedHashMap<String, LanServiceRecord>()

    @Volatile
    private var activeDiscoveryListener: NsdManager.DiscoveryListener? = null

    private val _state = MutableStateFlow(NetworkToolkitState())
    val state: StateFlow<NetworkToolkitState> = _state.asStateFlow()

    fun runDnsLookup(hostInput: String): Boolean {
        val host = NetworkInputValidator.validateHost(hostInput).getOrElse { error ->
            _state.update { it.copy(errorMessage = error.message ?: "Invalid host.") }
            return false
        }
        if (executor.isShutdown) {
            _state.update { it.copy(errorMessage = "Diagnostics engine is closed.") }
            return false
        }
        if (!checkInProgress.compareAndSet(false, true)) {
            _state.update { it.copy(errorMessage = "Wait for the current network check to finish.") }
            return false
        }

        _state.update {
            it.copy(
                isBusy = true,
                statusMessage = "Resolving $host...",
                errorMessage = null
            )
        }
        executor.execute {
            try {
                val startNs = System.nanoTime()
                val resolved = InetAddress.getAllByName(host)
                    .mapNotNull { it.hostAddress }
                    .distinct()
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                _state.update {
                    it.copy(
                        isBusy = false,
                        dnsResult = DnsLookupResult(host, resolved, elapsedMs),
                        statusMessage = "Resolved ${resolved.size} address(es) in $elapsedMs ms",
                        errorMessage = null
                    )
                }
            } catch (_: UnknownHostException) {
                _state.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "DNS lookup failed",
                        errorMessage = "Could not resolve '$host'."
                    )
                }
            } catch (_: SecurityException) {
                _state.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "DNS lookup denied",
                        errorMessage = "Network permission is required to resolve hosts."
                    )
                }
            } finally {
                checkInProgress.set(false)
            }
        }
        return true
    }

    fun runTcpPortCheck(hostInput: String, portInput: String, timeoutMs: Int = DEFAULT_TIMEOUT_MS): Boolean {
        val host = NetworkInputValidator.validateHost(hostInput).getOrElse { error ->
            _state.update { it.copy(errorMessage = error.message ?: "Invalid host.") }
            return false
        }
        val port = NetworkInputValidator.validatePort(portInput).getOrElse { error ->
            _state.update { it.copy(errorMessage = error.message ?: "Invalid port.") }
            return false
        }
        val safeTimeoutMs = timeoutMs.coerceIn(MIN_TIMEOUT_MS, MAX_TIMEOUT_MS)
        if (executor.isShutdown) {
            _state.update { it.copy(errorMessage = "Diagnostics engine is closed.") }
            return false
        }
        if (!checkInProgress.compareAndSet(false, true)) {
            _state.update { it.copy(errorMessage = "Wait for the current network check to finish.") }
            return false
        }

        _state.update {
            it.copy(
                isBusy = true,
                statusMessage = "Checking $host:$port...",
                errorMessage = null
            )
        }
        executor.execute {
            val startNs = System.nanoTime()
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), safeTimeoutMs)
                }
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                _state.update {
                    it.copy(
                        isBusy = false,
                        portResult = TcpPortCheckResult(host, port, true, elapsedMs, "TCP handshake succeeded"),
                        statusMessage = "$host:$port reachable ($elapsedMs ms)",
                        errorMessage = null
                    )
                }
            } catch (e: IOException) {
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                _state.update {
                    it.copy(
                        isBusy = false,
                        portResult = TcpPortCheckResult(
                            host = host,
                            port = port,
                            reachable = false,
                            latencyMs = elapsedMs,
                            detail = e.message?.takeIf { msg -> msg.isNotBlank() } ?: "Connection failed"
                        ),
                        statusMessage = "$host:$port unreachable",
                        errorMessage = null
                    )
                }
            } catch (_: SecurityException) {
                _state.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "TCP check denied",
                        errorMessage = "Network permission is required for TCP reachability checks."
                    )
                }
            } finally {
                checkInProgress.set(false)
            }
        }
        return true
    }

    fun startDiscovery(serviceType: String = _state.value.activeServiceType): Boolean {
        val manager = nsdManager
        if (manager == null) {
            _state.update { it.copy(errorMessage = "mDNS discovery service is unavailable.") }
            return false
        }
        stopDiscovery()
        synchronized(servicesLock) {
            servicesMap.clear()
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                if (activeDiscoveryListener !== this) return
                activeDiscoveryListener = null
                _state.update {
                    it.copy(
                        isDiscovering = false,
                        statusMessage = "Discovery failed",
                        errorMessage = "Could not start mDNS discovery (code $errorCode)."
                    )
                }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                if (activeDiscoveryListener !== this) return
                activeDiscoveryListener = null
                _state.update { it.copy(isDiscovering = false) }
            }

            override fun onDiscoveryStarted(serviceType: String) {
                if (activeDiscoveryListener !== this) return
                _state.update {
                    it.copy(
                        isDiscovering = true,
                        activeServiceType = serviceType,
                        discoveredServices = emptyList(),
                        statusMessage = "Discovering $serviceType...",
                        errorMessage = null
                    )
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                if (activeDiscoveryListener !== this) return
                activeDiscoveryListener = null
                _state.update {
                    it.copy(
                        isDiscovering = false,
                        statusMessage = "Discovery stopped"
                    )
                }
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (activeDiscoveryListener !== this) return
                val record = LanServiceRecord(
                    serviceName = serviceInfo.serviceName.orEmpty(),
                    serviceType = serviceInfo.serviceType.orEmpty()
                )
                if (record.serviceName.isBlank()) return
                val snapshot = synchronized(servicesLock) {
                    if (activeDiscoveryListener !== this) return
                    if (!servicesMap.containsKey(record.serviceName) && servicesMap.size >= MAX_DISCOVERED_SERVICES) {
                        val oldestKey = servicesMap.keys.firstOrNull()
                        if (oldestKey != null) {
                            servicesMap.remove(oldestKey)
                        }
                    }
                    servicesMap[record.serviceName] = record
                    servicesMap.values.toList()
                }
                _state.update { it.copy(discoveredServices = snapshot) }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                if (activeDiscoveryListener !== this) return
                val name = serviceInfo.serviceName ?: return
                val snapshot = synchronized(servicesLock) {
                    if (activeDiscoveryListener !== this) return
                    servicesMap.remove(name)
                    servicesMap.values.toList()
                }
                _state.update { it.copy(discoveredServices = snapshot) }
            }
        }

        return try {
            activeDiscoveryListener = listener
            manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
            true
        } catch (e: IllegalArgumentException) {
            activeDiscoveryListener = null
            _state.update { it.copy(isDiscovering = false, errorMessage = e.message ?: "Invalid service type.") }
            false
        } catch (_: SecurityException) {
            activeDiscoveryListener = null
            _state.update { it.copy(isDiscovering = false, errorMessage = "Permission denied for mDNS discovery.") }
            false
        }
    }

    fun stopDiscovery() {
        val listener = activeDiscoveryListener ?: return
        activeDiscoveryListener = null
        try {
            nsdManager?.stopServiceDiscovery(listener)
        } catch (_: IllegalArgumentException) {
            // Listener already unregistered by the system.
        }
        _state.update { it.copy(isDiscovering = false) }
    }

    fun clearServices() {
        synchronized(servicesLock) {
            servicesMap.clear()
        }
        _state.update { it.copy(discoveredServices = emptyList()) }
    }

    fun release() {
        stopDiscovery()
        executor.shutdown()
    }

    companion object {
        private const val DEFAULT_TIMEOUT_MS = 2_000
        private const val MIN_TIMEOUT_MS = 200
        private const val MAX_TIMEOUT_MS = 5_000
        private const val MAX_DISCOVERED_SERVICES = 50
    }
}
