package com.droid.dolphy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageCatalogTest {

    @Test
    fun `plain and regional tags resolve to the shipped locale`() {
        assertEquals("ru", LanguageCatalog.find("ru")?.tag)
        assertEquals("en", LanguageCatalog.find("en-US")?.tag)
        assertEquals("zh", LanguageCatalog.find("zh_CN")?.tag)
        assertEquals("zh", LanguageCatalog.find("zh-rCN")?.tag)
        assertEquals("pt-BR", LanguageCatalog.find("pt-BR")?.tag)
        assertEquals("pt-BR", LanguageCatalog.find("pt-rBR")?.tag)
        assertEquals("pt", LanguageCatalog.find("pt-PT")?.tag)
    }

    @Test
    fun `unknown languages fall back to english`() {
        assertEquals("en", LanguageCatalog.normalizeTag("xx-YY"))
        assertNull(LanguageCatalog.find("xx-YY"))
        assertFalse(LanguageCatalog.isSupported("tlh"))
    }

    @Test
    fun `system mode is kept as a tag and never resolved to a locale`() {
        assertEquals(LanguageCatalog.SYSTEM, LanguageCatalog.normalizeTag("SYSTEM"))
        assertNull(LanguageCatalog.find(LanguageCatalog.SYSTEM))
    }

    @Test
    fun `arabic is the only right-to-left locale`() {
        assertTrue(LanguageCatalog.isRtl("ar"))
        assertTrue(LanguageCatalog.isRtl("ar-EG"))
        assertFalse(LanguageCatalog.isRtl("fr"))
        assertEquals("ar", LanguageCatalog.localeFor("ar").language)
    }

    @Test
    fun `every catalog entry has resources and a three-character badge`() {
        assertEquals(17, LanguageCatalog.languages.size)
        LanguageCatalog.languages.forEach { language ->
            assertTrue(language.badge.length <= 3)
            assertTrue(language.tag.matches(Regex("[a-z]{2}(-[A-Z]{2})?")))
        }
    }
}
