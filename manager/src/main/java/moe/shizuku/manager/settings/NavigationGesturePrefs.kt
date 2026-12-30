package moe.shizuku.manager.settings

import android.content.Context
import android.content.SharedPreferences
import moe.shizuku.manager.ShizukuSettings

class NavigationGesturePrefs private constructor(
    private val prefs: SharedPreferences
) {

    companion object {
        private const val RES_NAME = "navigation_gesture_prefs"
        @Volatile
        private var INSTANCE: NavigationGesturePrefs? = null

        fun getInstance(context: Context): NavigationGesturePrefs {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: NavigationGesturePrefs(
                    context.applicationContext.getSharedPreferences(RES_NAME, Context.MODE_PRIVATE)
                ).also { INSTANCE = it }
            }
        }
    }

    private val USE_GESTURE_NAVIGATION = "use_gesture_navigation"
    private val GESTURE_SENSITIVITY = "gesture_sensitivity"
    private val BACK_GESTURE_INSET = "back_gesture_inset"
    private val EDGE_GESTURE_ENABLED = "edge_gesture_enabled"

    fun isGestureNavigationEnabled(): Boolean {
        return prefs.getBoolean(USE_GESTURE_NAVIGATION, !ShizukuSettings.isClassicNav())
    }

    fun setGestureNavigationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(USE_GESTURE_NAVIGATION, enabled).apply()
        ShizukuSettings.setClassicNav(!enabled)
    }

    fun getGestureSensitivity(): Int {
        return prefs.getInt(GESTURE_SENSITIVITY, 50)
    }

    fun setGestureSensitivity(value: Int) {
        prefs.edit().putInt(GESTURE_SENSITIVITY, value.coerceIn(0, 100)).apply()
    }

    fun getBackGestureInset(): Int {
        return prefs.getInt(BACK_GESTURE_INSET, 24)
    }

    fun setBackGestureInset(value: Int) {
        prefs.edit().putInt(BACK_GESTURE_INSET, value.coerceIn(0, 100)).apply()
    }

    fun isEdgeGestureEnabled(): Boolean {
        return prefs.getBoolean(EDGE_GESTURE_ENABLED, true)
    }

    fun setEdgeGestureEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(EDGE_GESTURE_ENABLED, enabled).apply()
    }
}