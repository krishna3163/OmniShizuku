package moe.shizuku.manager.utils

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Safely creates [PendingIntent] instances without crashing the process when the
 * system server has died ([android.os.DeadSystemRuntimeException]) or throws a
 * transient IPC [RuntimeException].
 */
object PendingIntentCompatUtils {

    private const val TAG = "PendingIntentCompat"

    fun getActivityOrNull(
        context: Context,
        requestCode: Int,
        intent: Intent,
        flags: Int
    ): PendingIntent? = try {
        PendingIntent.getActivity(context, requestCode, intent, flags)
    } catch (e: RuntimeException) {
        Log.w(TAG, "Failed to create activity PendingIntent", e)
        null
    }

    fun getBroadcastOrNull(
        context: Context,
        requestCode: Int,
        intent: Intent,
        flags: Int
    ): PendingIntent? = try {
        PendingIntent.getBroadcast(context, requestCode, intent, flags)
    } catch (e: RuntimeException) {
        Log.w(TAG, "Failed to create broadcast PendingIntent", e)
        null
    }
}
