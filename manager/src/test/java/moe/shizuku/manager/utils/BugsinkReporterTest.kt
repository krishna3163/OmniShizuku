package moe.shizuku.manager.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BugsinkReporterTest {

    @Test
    fun parseDsn_acceptsBugsinkAndGlitchTipFormatsAndRejectsInvalid() {
        val bugsink = BugsinkReporter.parseDsn("https://abc123key@bugsink.example.com/1")
        assertNotNull(bugsink)
        assertEquals("https://bugsink.example.com/api/1/store/", bugsink!!.storeUrl)
        assertEquals("abc123key", bugsink.publicKey)

        val glitchTipWithSubpath = BugsinkReporter.parseDsn("https://pubKey@app.glitchtip.local:8443/sentry/42")
        assertNotNull(glitchTipWithSubpath)
        assertEquals("https://app.glitchtip.local:8443/sentry/api/42/store/", glitchTipWithSubpath!!.storeUrl)

        assertNull(BugsinkReporter.parseDsn(""))
        assertNull(BugsinkReporter.parseDsn("not-a-url"))
        assertNull(BugsinkReporter.parseDsn("https://no-key.example.com/1"))
    }
}
