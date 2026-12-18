package moe.shizuku.manager.ktx

import android.content.ActivityNotFoundException
import android.content.Context
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import moe.shizuku.manager.R

/**
 * Launches an [ActivityResultLauncher] without crashing on devices that lack a matching
 * system handler (e.g. stripped ROMs or profiles without a DocumentsUI file picker).
 */
fun <I> ActivityResultLauncher<I>.launchSafely(
    context: Context,
    input: I,
    fallbackMessage: String? = null
): Boolean = try {
    launch(input)
    true
} catch (_: ActivityNotFoundException) {
    val msg = fallbackMessage ?: context.getString(R.string.tile_action_not_found)
    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    false
}
