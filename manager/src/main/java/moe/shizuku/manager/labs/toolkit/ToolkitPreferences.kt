package moe.shizuku.manager.labs.toolkit

import android.content.Context
import android.content.SharedPreferences

/**
 * Lightweight preference store for Labs Toolkit consent and pinned tools.
 */
class ToolkitPreferences(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun hasAcceptedCurrentConsent(): Boolean {
        val acceptedVersion = prefs.getInt(KEY_CONSENT_VERSION, 0)
        return acceptedVersion >= CURRENT_CONSENT_VERSION
    }

    fun recordConsentAccepted() {
        prefs.edit()
            .putInt(KEY_CONSENT_VERSION, CURRENT_CONSENT_VERSION)
            .putLong(KEY_CONSENT_TIMESTAMP_MS, System.currentTimeMillis())
            .apply()
    }

    fun revokeConsent() {
        prefs.edit()
            .remove(KEY_CONSENT_VERSION)
            .remove(KEY_CONSENT_TIMESTAMP_MS)
            .apply()
    }

    fun pinnedToolIds(): Set<String> =
        prefs.getStringSet(KEY_PINNED_TOOLS, emptySet())?.toSet().orEmpty()

    fun togglePinnedTool(toolId: String): Set<String> {
        val next = pinnedToolIds().toMutableSet()
        if (!next.add(toolId)) {
            next.remove(toolId)
        }
        prefs.edit().putStringSet(KEY_PINNED_TOOLS, next).apply()
        return next
    }

    companion object {
        const val PREFS_NAME = "labs_toolkit_prefs"
        const val CURRENT_CONSENT_VERSION = 1

        private const val KEY_CONSENT_VERSION = "consent_version"
        private const val KEY_CONSENT_TIMESTAMP_MS = "consent_timestamp_ms"
        private const val KEY_PINNED_TOOLS = "pinned_tool_ids"
    }
}
