package moe.shizuku.manager.ui.screen

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSearchTest {

    @Test
    fun matchesPartialWordsAndSingleEditTypos() {
        assertTrue(fuzzyCatalogMatch("Firewall for network access", "fire"))
        assertTrue(fuzzyCatalogMatch("Firewall for network access", "firewal"))
        assertTrue(fuzzyCatalogMatch("Firewall for network access", "network acces"))
    }

    @Test
    fun requiresEverySearchTermAndDoesNotMatchUnrelatedTypos() {
        assertFalse(fuzzyCatalogMatch("Firewall for network access", "firewall dns"))
        assertFalse(fuzzyCatalogMatch("Firewall for network access", "flrewalx"))
    }

    @Test
    fun blankQueryMatchesEverything() {
        assertTrue(fuzzyCatalogMatch("Any repository", "  "))
    }
}
