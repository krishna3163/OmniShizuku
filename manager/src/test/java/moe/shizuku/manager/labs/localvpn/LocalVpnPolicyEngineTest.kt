package moe.shizuku.manager.labs.localvpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalVpnPolicyEngineTest {

    @Test
    fun tempAllowOverridesTempBlockAndPermBlock() {
        val now = 1_000_000L
        val rules = listOf(
            DomainRule("1", "ads.example.com", DomainRuleType.BLOCK),
            DomainRule("2", "ads.example.com", DomainRuleType.TEMP_BLOCK, expiresAtMs = now + 60_000L),
            DomainRule("3", "ads.example.com", DomainRuleType.TEMP_ALLOW, expiresAtMs = now + 60_000L)
        )
        val engine = LocalVpnPolicyEngine(userRules = rules)
        assertEquals(PolicyAction.ALLOW, engine.evaluate("ads.example.com", nowMs = now).action)
    }

    @Test
    fun expiredTempRuleIsIgnored() {
        val now = 1_000_000L
        val rules = listOf(
            DomainRule("1", "tracker.example.com", DomainRuleType.BLOCK),
            DomainRule("2", "tracker.example.com", DomainRuleType.TEMP_ALLOW, expiresAtMs = now - 1L)
        )
        val engine = LocalVpnPolicyEngine(userRules = rules)
        assertEquals(PolicyAction.BLOCK, engine.evaluate("tracker.example.com", nowMs = now).action)
    }

    @Test
    fun permAllowOverridesCategoryBlocklist() {
        val engine = LocalVpnPolicyEngine(
            userRules = listOf(DomainRule("1", "metrics.good.com", DomainRuleType.ALLOW)),
            enabledCategories = setOf(BlockCategory.TRACKERS),
            categoryDomains = mapOf(BlockCategory.TRACKERS to setOf("good.com"))
        )
        assertEquals(PolicyAction.ALLOW, engine.evaluate("metrics.good.com").action)
        assertEquals(PolicyAction.BLOCK, engine.evaluate("other.good.com").action)
    }

    @Test
    fun wildcardPatternMatchesSubdomainsOnly() {
        assertTrue(LocalVpnPolicyEngine.matchesPattern("ads.example.com", "*.example.com"))
        assertTrue(LocalVpnPolicyEngine.matchesPattern("a.b.example.com", "*.example.com"))
        assertFalse(LocalVpnPolicyEngine.matchesPattern("example.com", "*.example.com"))
    }

    @Test
    fun normalizesCaseAndTrailingDot() {
        assertEquals("ads.example.com", LocalVpnPolicyEngine.normalizeDomain("  ADS.Example.COM. "))
        assertNull(LocalVpnPolicyEngine.normalizeDomain("bad..domain.com"))
        assertNull(LocalVpnPolicyEngine.normalizeDomain("http://example.com/path"))
    }

    @Test
    fun detectsRuleAndAppRoutingConflicts() {
        val rules = listOf(
            DomainRule("1", "conflict.com", DomainRuleType.ALLOW),
            DomainRule("2", "conflict.com", DomainRuleType.BLOCK)
        )
        val routing = AppRoutingConfig(
            mode = AppRoutingMode.INCLUDE_SELECTED,
            includedPackages = setOf("com.example.app"),
            excludedPackages = setOf("com.example.app")
        )
        assertEquals(2, LocalVpnPolicyEngine.detectConflicts(rules, routing).size)
    }
}
