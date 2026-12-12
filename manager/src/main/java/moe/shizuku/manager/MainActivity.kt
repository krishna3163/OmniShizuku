package moe.shizuku.manager

import android.os.Bundle
import androidx.core.content.pm.PackageInfoCompat
import moe.shizuku.manager.home.HomeActivity

class MainActivity : HomeActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Compose may try to unparcel rememberSaveable values written by a previous app
        // version. If a saved state crosses an upgrade, a removed/renamed Serializable
        // class can crash before the first screen is composed. Keep normal process/rotation
        // restoration, but discard only state created by a different installed version.
        val statePreferences = getSharedPreferences(STATE_PREFERENCES, MODE_PRIVATE)
        val currentVersion = PackageInfoCompat.getLongVersionCode(
            packageManager.getPackageInfo(packageName, 0)
        )
        val previousVersion = statePreferences.getLong(KEY_LAST_VERSION, -1L)
        val compatibleState = savedInstanceState.takeIf { previousVersion == currentVersion }

        super.onCreate(compatibleState)
        statePreferences.edit().putLong(KEY_LAST_VERSION, currentVersion).apply()
        ShizukuSettings.initialize(this)
    }

    private companion object {
        const val STATE_PREFERENCES = "main_activity_state"
        const val KEY_LAST_VERSION = "last_version_code"
    }
}
