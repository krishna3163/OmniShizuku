package moe.shizuku.manager.labs.localvpn

import java.util.Locale

/**
 * Pure Kotlin deterministic domain policy evaluator.
 *
 * Explicit precedence (highest to lowest):
 * 1. Active temporary allow (unexpired)
 * 2. Active temporary block (unexpired)
 * 3. Permanent user allowlist
 * 4. Permanent user denylist
 * 5. Enabled blocklist category entries
 * 6. Default allow
 */
class LocalVpnPolicyEngine(
    userRules: List<DomainRule> = emptyList(),
    private val enabledCategories: Set<BlockCategory> = setOf(BlockCategory.ADS, BlockCategory.TRACKERS),
    categoryDomains: Map<BlockCategory, Set<String>> = emptyMap()
) {
    private val tempAllowRules: List<DomainRule>
    private val tempBlockRules: List<DomainRule>
    private val permAllowRules: List<DomainRule>
    private val permBlockRules: List<DomainRule>
    private val normalizedCategoryDomains: Map<BlockCategory, Set<String>>

    init {
        tempAllowRules = userRules.filter { it.type == DomainRuleType.TEMP_ALLOW }
            .mapNotNull { rule -> normalizePattern(rule.pattern)?.let { rule.copy(pattern = it) } }
        tempBlockRules = userRules.filter { it.type == DomainRuleType.TEMP_BLOCK }
            .mapNotNull { rule -> normalizePattern(rule.pattern)?.let { rule.copy(pattern = it) } }
        permAllowRules = userRules.filter { it.type == DomainRuleType.ALLOW }
            .mapNotNull { rule -> normalizePattern(rule.pattern)?.let { rule.copy(pattern = it) } }
        permBlockRules = userRules.filter { it.type == DomainRuleType.BLOCK }
            .mapNotNull { rule -> normalizePattern(rule.pattern)?.let { rule.copy(pattern = it) } }
        normalizedCategoryDomains = categoryDomains.mapValues { (_, domains) ->
            domains.mapNotNull { normalizeDomain(it) }.toSet()
        }
    }

    fun evaluate(rawDomain: String, nowMs: Long = System.currentTimeMillis()): PolicyDecision {
        val domain = normalizeDomain(rawDomain)
            ?: return PolicyDecision(
                action = PolicyAction.ALLOW,
                reason = "Invalid or empty domain; failed open.",
                source = "fail_open"
            )

        findMatch(domain, tempAllowRules, nowMs)?.let { rule ->
            return PolicyDecision(
                action = PolicyAction.ALLOW,
                reason = "Matched temporary allow rule (${rule.pattern}).",
                matchedPattern = rule.pattern,
                source = rule.source
            )
        }

        findMatch(domain, tempBlockRules, nowMs)?.let { rule ->
            return PolicyDecision(
                action = PolicyAction.BLOCK,
                reason = "Matched temporary block rule (${rule.pattern}).",
                matchedPattern = rule.pattern,
                source = rule.source
            )
        }

        findMatch(domain, permAllowRules, nowMs)?.let { rule ->
            return PolicyDecision(
                action = PolicyAction.ALLOW,
                reason = "Matched allowlist rule (${rule.pattern}).",
                matchedPattern = rule.pattern,
                source = rule.source
            )
        }

        findMatch(domain, permBlockRules, nowMs)?.let { rule ->
            return PolicyDecision(
                action = PolicyAction.BLOCK,
                reason = "Matched denylist rule (${rule.pattern}).",
                matchedPattern = rule.pattern,
                source = rule.source,
                category = rule.category
            )
        }

        for (category in enabledCategories) {
            val domains = normalizedCategoryDomains[category] ?: continue
            val matched = findCategoryDomainMatch(domain, domains)
            if (matched != null) {
                return PolicyDecision(
                    action = PolicyAction.BLOCK,
                    reason = "Blocked by ${category.label} list ($matched).",
                    matchedPattern = matched,
                    source = "blocklist:${category.name.lowercase(Locale.ROOT)}",
                    category = category
                )
            }
        }

        return PolicyDecision(
            action = PolicyAction.ALLOW,
            reason = "No matching rule; allowed by default.",
            source = "default"
        )
    }

    private fun findMatch(domain: String, rules: List<DomainRule>, nowMs: Long): DomainRule? {
        for (rule in rules) {
            if (rule.isExpired(nowMs)) continue
            if (matchesPattern(domain, rule.pattern)) {
                return rule
            }
        }
        return null
    }

    private fun findCategoryDomainMatch(domain: String, domainSet: Set<String>): String? {
        if (domainSet.isEmpty()) return null
        if (domain in domainSet) return domain
        var idx = domain.indexOf('.')
        while (idx != -1 && idx + 1 < domain.length) {
            val parent = domain.substring(idx + 1)
            if (parent in domainSet) return parent
            idx = domain.indexOf('.', idx + 1)
        }
        return null
    }

    companion object {
        fun normalizeDomain(value: String): String? {
            val candidate = value.trim().removeSuffix(".").lowercase(Locale.ROOT)
            if (candidate.isEmpty() || candidate.length > 253) return null
            if (candidate.contains("..") || candidate.contains(' ') || candidate.contains('/')) return null
            val labels = candidate.split('.')
            if (labels.any { it.isEmpty() || it.length > 63 || it.startsWith('-') || it.endsWith('-') }) {
                return null
            }
            if (!labels.all { label -> label.all { it.isLetterOrDigit() || it == '-' || it == '_' } }) {
                return null
            }
            return candidate
        }

        fun normalizePattern(value: String): String? {
            val trimmed = value.trim().removeSuffix(".").lowercase(Locale.ROOT)
            if (trimmed.isEmpty()) return null
            return if (trimmed.startsWith("*.")) {
                val base = normalizeDomain(trimmed.removePrefix("*.")) ?: return null
                "*.$base"
            } else {
                normalizeDomain(trimmed)
            }
        }

        fun matchesPattern(domain: String, pattern: String): Boolean {
            return if (pattern.startsWith("*.")) {
                val base = pattern.removePrefix("*.")
                domain.endsWith(".$base") && domain.length > base.length + 1
            } else {
                domain == pattern || domain.endsWith(".$pattern")
            }
        }

        fun detectConflicts(
            userRules: List<DomainRule>,
            appRouting: AppRoutingConfig,
            nowMs: Long = System.currentTimeMillis()
        ): List<PolicyConflict> {
            val conflicts = mutableListOf<PolicyConflict>()
            val active = userRules.filterNot { it.isExpired(nowMs) }
            val allowPatterns = active
                .filter { it.type == DomainRuleType.ALLOW || it.type == DomainRuleType.TEMP_ALLOW }
                .mapNotNull { normalizePattern(it.pattern) }
                .toSet()
            val blockPatterns = active
                .filter { it.type == DomainRuleType.BLOCK || it.type == DomainRuleType.TEMP_BLOCK }
                .mapNotNull { normalizePattern(it.pattern) }
                .toSet()

            for (pattern in allowPatterns.intersect(blockPatterns)) {
                conflicts += PolicyConflict(
                    pattern = pattern,
                    description = "Present in both allow and block rules; allow rule takes precedence."
                )
            }

            val overlapApps = appRouting.includedPackages.intersect(appRouting.excludedPackages)
            for (pkg in overlapApps) {
                conflicts += PolicyConflict(
                    pattern = pkg,
                    description = "App appears in both Include and Exclude lists; active mode (${appRouting.mode.label}) decides."
                )
            }
            return conflicts
        }
    }
}
