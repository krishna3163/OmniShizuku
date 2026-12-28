package moe.shizuku.manager.adb

/**
 * The only apps whose windows are read for the wireless ADB pairing code or typed into with the
 * stored PIN: the system settings apps of phones and TVs. Matched exactly. A name that merely
 * contains "settings" is not trusted, because any app can choose such a package name.
 */
internal object TrustedSettingsPackages {
    private val EXACT = setOf("com.android.settings", "com.android.tv.settings")

    fun all(): Set<String> = EXACT

    fun isTrusted(packageName: String?): Boolean = packageName != null && packageName in EXACT
}
