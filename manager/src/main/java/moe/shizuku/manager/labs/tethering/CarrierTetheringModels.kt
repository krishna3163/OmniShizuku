package moe.shizuku.manager.labs.tethering

import kotlinx.serialization.Serializable

data class TetheringDashboardState(
    val wifiHotspotActive: Boolean,
    val usbTetheringActive: Boolean,
    val bluetoothTetheringActive: Boolean,
    val ethernetTetheringActive: Boolean,
    val hotspotSsid: String?,
    val hotspotBand: String?,
    val hotspotSecurity: String?,
    val activeInterfaces: List<String>,
    val connectedClients: List<TetherClientInfo>,
    val carrierInfo: CarrierReadOnlyInfo
)

data class TetherClientInfo(
    val ipAddress: String,
    val macAddress: String?,
    val interfaceName: String,
    val state: String
)

data class CarrierReadOnlyInfo(
    val carrierName: String?,
    val simStateLabel: String,
    val networkOperator: String?,
    val mobileNetworkType: String?,
    val subscriptionCount: Int?,
    val tetherDunRequired: String?,
    val entitlementCheckState: String?,
    val tetherSupported: String?
)

@Serializable
data class TetheringAutomationConfig(
    val autoOffOnInactivity: Boolean = false,
    val inactivityMinutes: Int = 15,
    val notifyOnChargingStart: Boolean = false
)
