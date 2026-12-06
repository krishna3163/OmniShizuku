package moe.shizuku.manager.security

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import java.util.UUID

object SensitiveClipboard {

    private const val TOKEN_EXTRA = "moe.shizuku.manager.sensitive_clip_token"
    private const val CLEAR_DELAY_MILLIS = 60_000L
    private val handler = Handler(Looper.getMainLooper())

    fun put(context: Context, label: String, text: String): Boolean = runCatching {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
        val token = UUID.randomUUID().toString()
        val clip = ClipData.newPlainText(label, text)
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            putString(TOKEN_EXTRA, token)
        }
        clipboard.setPrimaryClip(clip)

        val delaySec = SecuritySettings.clipboardAutoClearSeconds
        if (delaySec > 0) {
            handler.postDelayed({
                runCatching {
                    val current = clipboard.primaryClip ?: return@runCatching
                    if (current.description.extras?.getString(TOKEN_EXTRA) == token) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            clipboard.clearPrimaryClip()
                        } else {
                            clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                        }
                    }
                }
            }, delaySec * 1000L)
        }
        true
    }.getOrDefault(false)
}
