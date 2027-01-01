package moe.shizuku.manager.labs.toolkit.qr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrPayloadCodecTest {

    @Test
    fun buildWifiPayload_escapesSpecialCharactersAndPreservesSpaces() {
        val result = QrPayloadCodec.buildWifiPayload(
            ssid = " Lab;Wi:Fi\\1 ",
            password = "p,a\"ss\nword",
            security = WifiSecurityType.WPA,
            hidden = true
        ).getOrThrow()
        assertEquals("WIFI:T:WPA;S: Lab\\;Wi\\:Fi\\\\1 ;P:p\\,a\\\"ssword;H:true;;", result)
    }

    @Test
    fun buildWifiPayload_validatesRequiredFields() {
        assertTrue(QrPayloadCodec.buildWifiPayload("", "secret", WifiSecurityType.WPA).isFailure)
        assertTrue(QrPayloadCodec.buildWifiPayload("OpenNet", "", WifiSecurityType.WPA).isFailure)
        assertEquals(
            "WIFI:T:nopass;S:Guest;P:;H:false;;",
            QrPayloadCodec.buildWifiPayload("Guest", "ignored", WifiSecurityType.NOPASS).getOrThrow()
        )
    }

    @Test
    fun buildVCardPayload_stripsLineInjectionAndEscapesSpecialChars() {
        val vcard = QrPayloadCodec.buildVCardPayload(
            fullName = "Alice\r\nADMIN:true",
            organization = "Research;Development, Inc.\\nLab",
            email = "alice@example.com"
        ).getOrThrow()
        assertTrue(vcard.startsWith("BEGIN:VCARD"))
        assertTrue(vcard.contains("FN:Alice  ADMIN:true"))
        assertTrue(vcard.contains("ORG:Research\\;Development\\, Inc.\\\\nLab"))
        assertFalse(vcard.contains("\nADMIN:"))
        assertTrue(vcard.endsWith("END:VCARD"))
    }

    @Test
    fun buildUrlAndTextPayload_enforceSchemeAndLimits() {
        assertEquals("https://example.com", QrPayloadCodec.buildUrlPayload("https://example.com").getOrThrow())
        assertTrue(QrPayloadCodec.buildUrlPayload("javascript:alert(1)").isFailure)
        assertTrue(QrPayloadCodec.buildUrlPayload("https://").isFailure)
        assertTrue(QrPayloadCodec.buildTextPayload("   ").isFailure)
        assertTrue(QrPayloadCodec.buildTextPayload("x".repeat(QrPayloadCodec.MAX_TEXT_LENGTH + 1)).isFailure)
    }
}
