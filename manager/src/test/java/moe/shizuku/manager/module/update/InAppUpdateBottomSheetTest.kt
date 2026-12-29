package moe.shizuku.manager.module.update

import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InAppUpdateBottomSheetTest {

    @Test
    fun formatDownloadSize_handlesNullZeroAndUnits() {
        assertNull(formatDownloadSize(null))
        assertNull(formatDownloadSize(0L))
        assertNull(formatDownloadSize(-10L))
        assertEquals("512 B", formatDownloadSize(512L))
        assertEquals("4 KB", formatDownloadSize(4 * 1024L))
        assertEquals("4.5 MB", formatDownloadSize((4.5 * 1024 * 1024).toLong()))
        assertEquals("47 MB", formatDownloadSize(47L * 1024 * 1024))
    }

    @Test
    fun formatDownloadStats_formatsProgressSpeedAndEta() {
        assertEquals(
            "11 MB of 47 MB",
            formatDownloadedOfTotal(11L * 1024 * 1024, 47L * 1024 * 1024)
        )
        assertEquals("3.9 MB/s", formatDownloadSpeed((3.9 * 1024 * 1024).toLong()))
        assertEquals("9 seconds left", formatEta(9L))
        assertEquals("1 second left", formatEta(1L))
        assertEquals("2 minutes left", formatEta(125L))
        assertEquals(
            "3.9 MB/s · 9 seconds left",
            formatSpeedAndEta((3.9 * 1024 * 1024).toLong(), 9L)
        )
        assertNull(formatEta(-1L))
        assertNull(formatDownloadSpeed(0L))
    }

    @Test
    fun normalizeVersionLabel_addsPrefixOnce() {
        assertEquals("v8.0.0-dev.2", normalizeVersionLabel("8.0.0-dev.2"))
        assertEquals("v8.0.2-dev.11", normalizeVersionLabel("v8.0.2-dev.11"))
        assertEquals("r42", normalizeVersionLabel("r42"))
        assertEquals("", normalizeVersionLabel("   "))
    }

    @Test
    fun isSafeExternalUrl_blocksUnsafeSchemes() {
        assertTrue(isSafeExternalUrl("https://github.com/krishna3163/OmniShizuku"))
        assertTrue(isSafeExternalUrl("http://example.com"))
        assertFalse(isSafeExternalUrl("javascript:alert(1)"))
        assertFalse(isSafeExternalUrl("file:///etc/passwd"))
        assertFalse(isSafeExternalUrl("intent://foo"))
    }

    @Test
    fun parseChangelogMarkdown_rendersHeadingsBulletsAndLinks() {
        val md = """
            ## What's Changed
            - Improved update sheet in #511
            - See [release notes](https://example.com/notes)
            **Full Changelog:** 8.0.2-dev.10...8.0.2-dev.11
        """.trimIndent()

        val parsed = parseChangelogMarkdown(
            markdown = md,
            repoBaseUrl = "https://github.com/krishna3163/OmniShizuku"
        )

        val text = parsed.text
        assertTrue(text.contains("What's Changed"))
        assertTrue(text.contains("• Improved update sheet in #511"))
        assertTrue(text.contains("• See release notes"))
        assertTrue(text.contains("Full Changelog:"))

        val boldSpans = parsed.spanStyles.filter { it.item.fontWeight == FontWeight.Bold }
        assertTrue(boldSpans.isNotEmpty())

        val linkUrls = parsed.getLinkAnnotations(0, text.length)
            .mapNotNull { (it.item as? LinkAnnotation.Url)?.url }
        assertTrue(linkUrls.contains("https://github.com/krishna3163/OmniShizuku/pull/511"))
        assertTrue(linkUrls.contains("https://example.com/notes"))
        assertTrue(linkUrls.contains("https://github.com/krishna3163/OmniShizuku/compare/8.0.2-dev.10...8.0.2-dev.11"))
        assertNotNull(linkUrls.firstOrNull())
    }
}
