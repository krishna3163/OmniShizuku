package moe.shizuku.manager.labs.toolkit.qr

/**
 * Supported offline structured QR payload formats.
 */
enum class QrPayloadType(val label: String) {
    WIFI("Wi-Fi"),
    VCARD("vCard"),
    URL("URL"),
    TEXT("Text")
}

/**
 * Security type values defined by the ZXing/Wi-Fi QR URI format.
 */
enum class WifiSecurityType(val label: String, val qrToken: String) {
    WPA("WPA/WPA2/WPA3", "WPA"),
    WEP("WEP", "WEP"),
    NOPASS("Open", "nopass")
}
