package com.droid.dolphy

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors

/** User-visible problem with the external USB IR adapter. */
sealed class UsbIrProblem {
    abstract val vendorId: Int
    abstract val productId: Int

    data class PermissionDenied(
        override val vendorId: Int,
        override val productId: Int
    ) : UsbIrProblem()

    data class InitFailed(
        override val vendorId: Int,
        override val productId: Int,
        val detail: String
    ) : UsbIrProblem()

    data class Unsupported(
        override val vendorId: Int,
        override val productId: Int,
        val label: String
    ) : UsbIrProblem()
}

/**
 * Small state machine around Android's USB permission dialog.
 *
 * - asks at most once per device until the user taps Retry or plugs the dongle again;
 * - keeps a denial so onResume does not reopen the dialog in a loop;
 * - forgets everything when the device is detached.
 */
internal class UsbPermissionGate {
    private var inFlight: Int? = null
    private var denied: Int? = null

    fun shouldRequest(deviceId: Int, hasPermission: Boolean): Boolean {
        if (hasPermission) return false
        if (inFlight == deviceId || denied == deviceId) return false
        inFlight = deviceId
        return true
    }

    fun onResult(deviceId: Int, granted: Boolean) {
        if (inFlight == deviceId) inFlight = null
        if (granted) {
            if (denied == deviceId) denied = null
        } else {
            denied = deviceId
        }
    }

    fun onAttach(deviceId: Int) {
        if (inFlight == deviceId) inFlight = null
        if (denied == deviceId) denied = null
    }

    fun onDetach(deviceId: Int) {
        if (inFlight == deviceId) inFlight = null
        if (denied == deviceId) denied = null
    }

    fun reset() {
        inFlight = null
        denied = null
    }
}

object UsbIrManager {
    private const val TAG = "UsbIrManager"
    private const val ACTION_USB_PERMISSION = "com.droid.dolphy.USB_PERMISSION"
    private const val PREFS_NAME = "dolphy_prefs"
    private const val PREF_DONT_SHOW_POPUP = "dont_show_usb_ir_popup"

    private data class DongleProfile(val name: String, val encoderType: String)

    private val SUPPORTED_DONGLES = mapOf(
        (0x10C4 to 0x8468) to DongleProfile("ZaZa Remote / Tiqiaa / Tview", "legacy_bulk_st"),
        (0x045E to 0x8468) to DongleProfile("ZaZa Remote / Tiqiaa / Tview", "legacy_bulk_st"),
        (0x045C to 0x0130) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0131) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0132) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0133) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0134) to DongleProfile("Ocrustar / ElkSmart", "elksmart_bulk"),
        (0x045C to 0x014A) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0184) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0189) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x018F) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x0195) to DongleProfile("ElkSmart D552/D226", "elksmart_bulk"),
        (0x045C to 0x02AA) to DongleProfile("ElkSmart Old Model", "elksmart_bulk")
    )

    private var appContext: Context? = null
    private var usbManager: UsbManager? = null
    private var prefs: SharedPreferences? = null
    private val permissionGate = UsbPermissionGate()
    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "UsbIrManager").apply { isDaemon = true }
    }

    @Volatile
    private var activeDevice: UsbDevice? = null
    private var activeConnection: UsbDeviceConnection? = null
    private var activeInterface: UsbInterface? = null
    private var outEndpoint: UsbEndpoint? = null
    private var inEndpoint: UsbEndpoint? = null
    private var activeProfile: DongleProfile? = null

    private var legacyEncoder = LegacyBulkStEncoder()
    private var elkSmartEncoder = ElkSmartBulkEncoder()

    @Volatile
    private var failedDeviceId: Int? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected

    private val _connectedDeviceName = MutableStateFlow<String?>(null)
    val connectedDeviceName: StateFlow<String?> = _connectedDeviceName

    private val _showPopup = MutableStateFlow(false)
    val showPopup: StateFlow<Boolean> = _showPopup

    private val _problem = MutableStateFlow<UsbIrProblem?>(null)
    val problem: StateFlow<UsbIrProblem?> = _problem

    private var isInitialized = false

    private fun deviceExtra(intent: Intent): UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
    } else {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
    }

    private fun hex(id: Int): String = "0x" + Integer.toHexString(id).uppercase()

    /** Stores the problem and opens the dialog activity once per new problem. */
    private fun publishProblem(problem: UsbIrProblem) {
        val current = _problem.value
        _problem.value = problem
        if (current == problem) return
        val app = appContext ?: return
        Handler(Looper.getMainLooper()).post {
            if (_problem.value != problem) return@post
            runCatching {
                app.startActivity(UsbIrDialogActivity.intentFor(app, problem))
            }.onFailure { Log.w(TAG, "Could not show USB IR dialog", it) }
        }
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val device = deviceExtra(intent) ?: return
                    if (isSupported(device)) {
                        failedDeviceId = null
                        permissionGate.onAttach(device.deviceId)
                        checkDevice(device)
                    } else {
                        val label = unsupportedAdapterLabel(device)
                        Log.i(
                            TAG,
                            "USB device attached but not a supported IR adapter: vid=${hex(device.vendorId)} pid=${hex(device.productId)}" +
                                (label?.let { " class=$it" } ?: "")
                        )
                        if (label != null) {
                            publishProblem(UsbIrProblem.Unsupported(device.vendorId, device.productId, label))
                        }
                    }
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val device = deviceExtra(intent) ?: return
                    permissionGate.onDetach(device.deviceId)
                    if (failedDeviceId == device.deviceId) failedDeviceId = null
                    val current = _problem.value
                    if (current != null && current.vendorId == device.vendorId && current.productId == device.productId) {
                        _problem.value = null
                    }
                    if (device.deviceName == activeDevice?.deviceName) {
                        releaseUsb()
                    }
                }
                ACTION_USB_PERMISSION -> {
                    val device = deviceExtra(intent) ?: return
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    permissionGate.onResult(device.deviceId, granted)
                    if (granted) {
                        Log.i(TAG, "USB permission granted for vid=${hex(device.vendorId)} pid=${hex(device.productId)}")
                        if (isSupported(device)) {
                            failedDeviceId = null
                            _problem.value = null
                            scheduleOpen(device)
                        }
                    } else {
                        Log.w(TAG, "USB permission denied for vid=${hex(device.vendorId)} pid=${hex(device.productId)}")
                        if (isSupported(device)) {
                            publishProblem(UsbIrProblem.PermissionDenied(device.vendorId, device.productId))
                        }
                    }
                }
            }
        }
    }

    fun init(context: Context) {
        if (isInitialized) return
        val app = context.applicationContext
        appContext = app
        usbManager = app.getSystemService(Context.USB_SERVICE) as? UsbManager
        prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(ACTION_USB_PERMISSION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            app.registerReceiver(usbReceiver, filter)
        }

        isInitialized = true
        scanDevices()
    }

    fun scanDevices() {
        val manager = usbManager ?: return
        val deviceList = manager.deviceList ?: return
        for (device in deviceList.values) {
            if (!isSupported(device)) continue
            if (_isConnected.value && activeDevice?.deviceId == device.deviceId) return
            if (failedDeviceId == device.deviceId && manager.hasPermission(device)) continue
            checkDevice(device)
            return
        }
    }

    internal fun isSupportedId(vendorId: Int, productId: Int): Boolean {
        return SUPPORTED_DONGLES.containsKey(vendorId to productId)
    }

    fun isSupported(device: UsbDevice): Boolean {
        return isSupportedId(device.vendorId, device.productId)
    }

    /** Returns a short chip/class label for a device we cannot drive, or null. */
    internal fun unsupportedAdapterLabel(device: UsbDevice): String? {
        usbSerialBridgeName(device.vendorId, device.productId)?.let { return it }
        val interfaces = (0 until device.interfaceCount).map { index ->
            val intf = device.getInterface(index)
            Triple(intf.interfaceClass, intf.interfaceSubclass, intf.interfaceProtocol)
        }
        if (isVendorDefinedHid(interfaces)) return "HID"
        return null
    }

    fun dismissPopup(dontShowAgain: Boolean = false) {
        if (dontShowAgain) {
            prefs?.edit()?.putBoolean(PREF_DONT_SHOW_POPUP, true)?.apply()
        }
        _showPopup.value = false
    }

    fun dismissProblem() {
        _problem.value = null
    }

    /** Retry after a denied permission or a failed initialization. */
    fun retryConnection() {
        _problem.value = null
        failedDeviceId = null
        permissionGate.reset()
        scanDevices()
    }

    private fun checkDevice(device: UsbDevice) {
        val manager = usbManager ?: return
        if (manager.hasPermission(device)) {
            scheduleOpen(device)
        } else if (permissionGate.shouldRequest(device.deviceId, false)) {
            requestPermission(device)
        }
    }

    private fun requestPermission(device: UsbDevice) {
        val context = appContext ?: return
        val manager = usbManager ?: return
        val intent = Intent(ACTION_USB_PERMISSION).apply {
            setPackage(context.packageName)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pi = PendingIntent.getBroadcast(context, 0, intent, flags)
        try {
            manager.requestPermission(device, pi)
            Log.i(TAG, "Requesting USB permission for vid=${hex(device.vendorId)} pid=${hex(device.productId)}")
        } catch (e: Exception) {
            Log.e(TAG, "USB permission request failed", e)
            permissionGate.onResult(device.deviceId, false)
            publishProblem(
                UsbIrProblem.InitFailed(
                    device.vendorId,
                    device.productId,
                    "Android could not show the USB permission dialog"
                )
            )
        }
    }

    private fun scheduleOpen(device: UsbDevice) {
        if (_isConnected.value && activeDevice?.deviceId == device.deviceId) return
        ioExecutor.execute {
            try {
                openDevice(device)
            } catch (e: Exception) {
                Log.e(TAG, "USB IR open crashed", e)
                publishOpenFailure(device, "Unexpected USB error: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    @Synchronized
    private fun openDevice(device: UsbDevice) {
        val manager = usbManager ?: return
        val profile = SUPPORTED_DONGLES[device.vendorId to device.productId] ?: return

        if (!manager.hasPermission(device)) {
            permissionGate.onResult(device.deviceId, false)
            publishProblem(UsbIrProblem.PermissionDenied(device.vendorId, device.productId))
            return
        }

        // Release any previous session before claiming a new device.
        if (activeDevice != null) {
            if (activeDevice?.deviceId == device.deviceId && _isConnected.value) return
            releaseUsb()
        }

        val candidates = buildEndpointCandidates(device)
        if (candidates.isEmpty()) {
            publishOpenFailure(device, "No bulk or interrupt IN/OUT endpoint pair")
            return
        }

        val conn = manager.openDevice(device)
        if (conn == null) {
            publishOpenFailure(device, "Android could not open the USB device")
            return
        }

        var lastFailure = "The dongle did not answer the handshake"
        try {
            for (candidate in candidates) {
                val intf = device.getInterface(candidate.interfaceIndex)
                val outEp = findEndpoint(intf, candidate.outNumber, UsbConstants.USB_DIR_OUT) ?: continue
                val inEp = findEndpoint(intf, candidate.inNumber, UsbConstants.USB_DIR_IN) ?: continue
                if (!conn.claimInterface(intf, true)) {
                    lastFailure = "Could not claim the USB interface"
                    continue
                }
                val legacy = LegacyBulkStEncoder()
                val elk = ElkSmartBulkEncoder()
                val handshakeOk = if (profile.encoderType == "elksmart_bulk") {
                    elk.openHandshake(conn, inEp, outEp, device.productId)
                } else {
                    legacy.openHandshake(conn, inEp, outEp)
                }
                if (!handshakeOk) {
                    lastFailure = "The dongle did not answer the handshake"
                    try { conn.releaseInterface(intf) } catch (_: Exception) {}
                    Log.w(
                        TAG,
                        "Handshake failed on interface ${candidate.interfaceIndex} " +
                            "(OUT ${hex(outEp.address)} IN ${hex(inEp.address)}) for ${hex(device.vendorId)}:${hex(device.productId)}"
                    )
                    continue
                }

                activeDevice = device
                activeConnection = conn
                activeInterface = intf
                outEndpoint = outEp
                inEndpoint = inEp
                activeProfile = profile
                legacyEncoder = legacy
                elkSmartEncoder = elk
                failedDeviceId = null
                _problem.value = null
                _isConnected.value = true
                _connectedDeviceName.value = profile.name

                val dontShow = prefs?.getBoolean(PREF_DONT_SHOW_POPUP, false) ?: false
                if (!dontShow) {
                    _showPopup.value = true
                }
                Log.i(
                    TAG,
                    "USB IR module connected: ${profile.name} (vid=${hex(device.vendorId)} pid=${hex(device.productId)}, " +
                        "interface=${candidate.interfaceIndex}, OUT=${hex(outEp.address)}, IN=${hex(inEp.address)})"
                )
                return
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error opening USB IR device", e)
            lastFailure = e.message ?: "USB error"
        }

        try { conn.close() } catch (_: Exception) {}
        publishOpenFailure(device, lastFailure)
    }

    private fun publishOpenFailure(device: UsbDevice, detail: String) {
        Log.w(
            TAG,
            "USB IR open failed for vid=${hex(device.vendorId)} pid=${hex(device.productId)}: $detail"
        )
        val stillAttached = usbManager?.deviceList?.values?.any { it.deviceId == device.deviceId } == true
        if (stillAttached) {
            failedDeviceId = device.deviceId
            publishProblem(UsbIrProblem.InitFailed(device.vendorId, device.productId, detail))
        }
    }

    private fun buildEndpointCandidates(device: UsbDevice): List<EndpointCandidate> {
        val infos = (0 until device.interfaceCount).map { index ->
            val intf = device.getInterface(index)
            val bulkOut = mutableListOf<Int>()
            val bulkIn = mutableListOf<Int>()
            val interruptOut = mutableListOf<Int>()
            val interruptIn = mutableListOf<Int>()
            for (i in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(i)
                val num = ep.address and 0x0F
                when (ep.type) {
                    UsbConstants.USB_ENDPOINT_XFER_BULK -> {
                        if (ep.direction == UsbConstants.USB_DIR_OUT) bulkOut.add(num) else bulkIn.add(num)
                    }
                    UsbConstants.USB_ENDPOINT_XFER_INT -> {
                        if (ep.direction == UsbConstants.USB_DIR_OUT) interruptOut.add(num) else interruptIn.add(num)
                    }
                }
            }
            InterfaceEndpointInfo(index, bulkOut, bulkIn, interruptOut, interruptIn)
        }
        return rankEndpointCandidates(infos)
    }

    private fun findEndpoint(intf: UsbInterface, number: Int, direction: Int): UsbEndpoint? {
        for (i in 0 until intf.endpointCount) {
            val ep = intf.getEndpoint(i)
            if ((ep.address and 0x0F) == number && ep.direction == direction && ep.type != UsbConstants.USB_ENDPOINT_XFER_CONTROL) {
                return ep
            }
        }
        return null
    }

    @Synchronized
    private fun releaseUsb() {
        try {
            activeInterface?.let { activeConnection?.releaseInterface(it) }
            activeConnection?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing USB", e)
        } finally {
            activeDevice = null
            activeConnection = null
            activeInterface = null
            outEndpoint = null
            inEndpoint = null
            activeProfile = null
            _isConnected.value = false
            _connectedDeviceName.value = null
            _showPopup.value = false
        }
    }

    @Synchronized
    fun transmit(frequency: Int, pattern: IntArray): Boolean {
        if (!_isConnected.value || activeConnection == null || outEndpoint == null) return false
        val profile = activeProfile ?: return false
        val conn = activeConnection ?: return false
        val outEp = outEndpoint ?: return false
        val isElk = profile.encoderType == "elksmart_bulk"

        val frames = if (isElk) {
            elkSmartEncoder.encode(frequency, pattern)
        } else {
            legacyEncoder.encode(frequency, pattern)
        } ?: return false

        try {
            val gapMs = if (isElk) elkSmartEncoder.interFrameDelayMs else 0
            for ((index, frame) in frames.withIndex()) {
                val sent = conn.bulkTransfer(outEp, frame, frame.size, 400)
                if (sent != frame.size) return false
                if (gapMs > 0 && index < frames.lastIndex) {
                    Thread.sleep(gapMs.toLong())
                }
            }
            val delayMs = if (isElk) {
                elkSmartEncoder.postTransmitDelayMs(pattern)
            } else {
                legacyEncoder.postTransmitDelayMs(pattern)
            }
            if (delayMs > 0) {
                Thread.sleep(delayMs.toLong())
            }
            inEndpoint?.let { drainUsb(conn, it, 60) }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error transmitting over USB", e)
            releaseUsb()
            return false
        }
    }
}
