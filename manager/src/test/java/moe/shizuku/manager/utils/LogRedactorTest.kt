package moe.shizuku.manager.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogRedactorTest {

    @Test
    fun redactsGitHubTokensAndBearerHeaders() {
        val raw = "Using token ghp_1234567890abcdef1234567890abcdef and Authorization: Bearer secret.jwt.token"
        val clean = LogRedactor.redact(raw)
        assertFalse(clean.contains("ghp_1234567890"))
        assertFalse(clean.contains("secret.jwt.token"))
        assertTrue(clean.contains("[REDACTED_GITHUB_TOKEN]"))
        assertTrue(clean.contains("Authorization: Bearer [REDACTED_TOKEN]"))
    }

    @Test
    fun redactsSentryDsnCredentialsAndEmails() {
        val raw = "DSN https://cf2db274009e40cca3e305a0b132ff8b@app.glitchtip.com/30542 user alice@example.com"
        val clean = LogRedactor.redact(raw)
        assertFalse(clean.contains("cf2db274009e40cca3e305a0b132ff8b"))
        assertFalse(clean.contains("alice@example.com"))
        assertTrue(clean.contains("https://[REDACTED_KEY]@app.glitchtip.com/30542"))
        assertTrue(clean.contains("[REDACTED_EMAIL]"))
    }

    @Test
    fun redactsWifiPskApiKeysAndDeviceSerial() {
        val raw = "network={ ssid=\"Home\" psk=\"MySecretWifi99\" } api_key=AIzaSyDummy12345 [ro.serialno]: [ABC123XYZ]"
        val clean = LogRedactor.redact(raw)
        assertFalse(clean.contains("MySecretWifi99"))
        assertFalse(clean.contains("AIzaSyDummy12345"))
        assertFalse(clean.contains("ABC123XYZ"))
        assertTrue(clean.contains("psk=[REDACTED_SECRET]"))
        assertTrue(clean.contains("api_key=[REDACTED_SECRET]"))
        assertTrue(clean.contains("[ro.serialno]: [[REDACTED_SERIAL]]"))
    }

    @Test
    fun redactsQuotedJsonSecrets() {
        val raw = """{"token":"abc123secret","password":"myPass!","api_key":"sk-9876543210"}"""
        val clean = LogRedactor.redact(raw)
        assertFalse(clean.contains("abc123secret"))
        assertFalse(clean.contains("myPass!"))
        assertFalse(clean.contains("sk-9876543210"))
    }

    @Test
    fun preservesNormalDiagnosticLines() {
        val raw = "04-12 10:00:00.123 I/ShizukuManager: Service started on API 35"
        assertEquals(raw, LogRedactor.redact(raw))
    }
}
