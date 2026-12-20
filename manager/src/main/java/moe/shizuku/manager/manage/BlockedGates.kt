package moe.shizuku.manager.manage

import moe.shizuku.manager.ShizukuSettings

/**
 * Backing storage abstraction for [GateStore], allowing deterministic JVM unit tests without
 * Android [android.content.SharedPreferences].
 */
internal interface GateBackend {
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun getStringSet(key: String): Set<String>
    fun putStringSet(key: String, values: Set<String>)
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

/**
 * Stateful gate store encapsulating preference keys and defensive-copy guarantees.
 *
 * Preserves existing persisted keys:
 * - `labs_gate_<key>`
 * - `labs_kept_<key>`
 *
 * Adds optional original AppOp mode tracking (`labs_mode_<key>_<pkg>`) so disabling or reverting
 * a restriction can restore the mode observed before OmniShizuku modified it instead of blindly
 * converting an existing `ignore` restriction to `allow`.
 */
internal class GateStore(private val backend: GateBackend) {

    fun isEnabled(key: String): Boolean =
        backend.getBoolean(ENABLED_PREFIX + key, true)

    fun setEnabled(key: String, enabled: Boolean) {
        backend.putBoolean(ENABLED_PREFIX + key, enabled)
    }

    /** What was on the list when the gate was last turned off. Always a defensive copy. */
    fun kept(key: String): Set<String> =
        backend.getStringSet(KEPT_PREFIX + key).toSet()

    fun setKept(key: String, packages: Set<String>) {
        backend.putStringSet(KEPT_PREFIX + key, packages.toSet())
    }

    fun originalMode(key: String, packageName: String): String? =
        backend.getString(modePrefKey(key, packageName))

    fun setOriginalMode(key: String, packageName: String, mode: String?) {
        val prefKey = modePrefKey(key, packageName)
        if (mode == null) {
            backend.remove(prefKey)
        } else {
            backend.putString(prefKey, mode)
        }
    }

    /**
     * Tracks an in-progress or interrupted master-gate transition (`"enabling"`, `"disabling"`,
     * or `"partial"`). Cleared only once a transition or rollback completes cleanly.
     */
    fun transitionState(key: String): String? =
        backend.getString(TRANSITION_PREFIX + key)

    fun setTransitionState(key: String, state: String?) {
        val prefKey = TRANSITION_PREFIX + key
        if (state == null) {
            backend.remove(prefKey)
        } else {
            backend.putString(prefKey, state)
        }
    }

    companion object {
        const val ENABLED_PREFIX = "labs_gate_"
        const val KEPT_PREFIX = "labs_kept_"
        const val MODE_PREFIX = "labs_mode_"
        const val TRANSITION_PREFIX = "labs_gate_transition_"

        fun modePrefKey(key: String, packageName: String): String =
            "${MODE_PREFIX}${key}_$packageName"
    }
}

/**
 * The gate on the two lists that are about an app op: firewall and background execution control
 * (internal key `AUTOSTART`).
 *
 * The hiding lists have one because their rule lives in this app - a signal is hidden while the app
 * says so, and the list of apps it is hidden for is kept either way. These two have no such rule:
 * what they act on is what the platform reports, so switching them off used to be impossible
 * without emptying the list.
 *
 * So the gate keeps the list itself. Turning it off writes down what was on the list and puts every
 * app on it back, leaving the list in place; turning it on puts the same apps back. Nothing is
 * guessed at in between, and a round trip through off and on returns exactly the apps that were
 * there before, which is what makes it safe to offer.
 *
 * Stored beside the rest of the settings, under a key per list: these are two settings somebody
 * changes on this screen, not state the platform owns.
 */
object BlockedGates {

    private val store by lazy {
        GateStore(object : GateBackend {
            override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
                ShizukuSettings.getPreferences().getBoolean(key, defaultValue)

            override fun putBoolean(key: String, value: Boolean) {
                ShizukuSettings.getPreferences().edit().putBoolean(key, value).apply()
            }

            override fun getStringSet(key: String): Set<String> =
                ShizukuSettings.getPreferences()
                    .getStringSet(key, emptySet())
                    .orEmpty()
                    // Copied: a set handed back by SharedPreferences is not one to mutate.
                    .toSet()

            override fun putStringSet(key: String, values: Set<String>) {
                ShizukuSettings.getPreferences().edit()
                    .putStringSet(key, values.toSet())
                    .apply()
            }

            override fun getString(key: String): String? =
                ShizukuSettings.getPreferences().getString(key, null)

            override fun putString(key: String, value: String) {
                ShizukuSettings.getPreferences().edit().putString(key, value).apply()
            }

            override fun remove(key: String) {
                ShizukuSettings.getPreferences().edit().remove(key).apply()
            }
        })
    }

    /** Whether the list is being applied. On until somebody says otherwise. */
    fun isEnabled(key: String): Boolean = store.isEnabled(key)

    fun setEnabled(key: String, enabled: Boolean) = store.setEnabled(key, enabled)

    /** What was on the list when the gate was last turned off. */
    fun kept(key: String): Set<String> = store.kept(key)

    fun setKept(key: String, packages: Set<String>) = store.setKept(key, packages)

    /** The AppOp mode captured before OmniShizuku restricted [packageName] under [key], if any. */
    fun originalMode(key: String, packageName: String): String? =
        store.originalMode(key, packageName)

    fun setOriginalMode(key: String, packageName: String, mode: String?) =
        store.setOriginalMode(key, packageName, mode)

    /** In-progress/interrupted transition marker for [key], or `null` when clean. */
    fun transitionState(key: String): String? = store.transitionState(key)

    fun setTransitionState(key: String, state: String?) = store.setTransitionState(key, state)
}
