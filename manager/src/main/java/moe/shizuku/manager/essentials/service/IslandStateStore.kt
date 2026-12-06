package moe.shizuku.manager.essentials.service

import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSession
import android.os.SystemClock
import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Single source of truth for Dynamic Island state (media / battery / notifications / timers).
 * Tracks notifications strictly by [NotifItem.key] so dismissed items are removed cleanly (#1740/#1711).
 */
object IslandStateStore {

    const val MAX_NOTIFICATIONS: Int = 6

    data class MediaItem(
        val packageName: String,
        val title: String,
        val artist: String,
        val isPlaying: Boolean,
        val token: MediaSession.Token? = null
    )

    data class NotifItem(
        val key: String,
        val packageName: String,
        val appName: String,
        val title: String,
        val text: String,
        val smallIcon: Icon?,
        val isOngoing: Boolean,
        val isChronometer: Boolean,
        val baseElapsedMs: Long,
        val contentIntent: PendingIntent?,
        val postTimeMs: Long
    )

    data class BatteryItem(
        val level: Int,
        val isCharging: Boolean,
        val pluggedType: Int
    )

    data class IslandSnapshot(
        val media: MediaItem? = null,
        val battery: BatteryItem? = null,
        val notifications: List<NotifItem> = emptyList(),
        val activeTimer: NotifItem? = null,
        val updatedAtMs: Long = 0L
    )

    private val _state = MutableStateFlow(IslandSnapshot())
    val state: StateFlow<IslandSnapshot> = _state.asStateFlow()

    fun upsertNotification(item: NotifItem) {
        _state.update { current ->
            val existing = current.notifications
            val index = existing.indexOfFirst { it.key == item.key }

            val list: MutableList<NotifItem> = when {
                index >= 0 -> existing.toMutableList().also { it[index] = item }
                else -> (listOf(item) + existing).toMutableList()
            }

            while (list.size > MAX_NOTIFICATIONS) {
                val oldest = list.minByOrNull { it.postTimeMs } ?: break
                list.remove(oldest)
            }

            val timer = when {
                item.isChronometer -> item
                current.activeTimer?.key == item.key -> null
                else -> current.activeTimer
            }?.takeIf { t -> list.any { it.key == t.key } }

            current.copy(
                notifications = list,
                activeTimer = timer,
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    fun removeNotification(key: String) {
        _state.update { current ->
            val list = current.notifications.filterNot { it.key == key }
            current.copy(
                notifications = list,
                activeTimer = current.activeTimer?.takeUnless { it.key == key },
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    fun clearNotifications() {
        _state.update { current ->
            current.copy(
                notifications = emptyList(),
                activeTimer = null,
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    fun updateMedia(media: MediaItem?) {
        _state.update { it.copy(media = media, updatedAtMs = System.currentTimeMillis()) }
    }

    fun updateBattery(level: Int, isCharging: Boolean, pluggedType: Int) {
        _state.update {
            it.copy(
                battery = BatteryItem(level, isCharging, pluggedType),
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    fun performMediaAction(context: Context, keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0)
        val up = KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0)

        val token = _state.value.media?.token
        if (token != null) {
            val sent = runCatching {
                val controller = MediaController(context, token)
                controller.transportControls.let { controls ->
                    when (keyCode) {
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            if (_state.value.media?.isPlaying == true) controls.pause() else controls.play()
                        }
                        KeyEvent.KEYCODE_MEDIA_NEXT -> controls.skipToNext()
                        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> controls.skipToPrevious()
                        else -> {
                            controller.dispatchMediaButtonEvent(down)
                            controller.dispatchMediaButtonEvent(up)
                        }
                    }
                }
            }.isSuccess
            if (sent) return
        }

        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return
            audioManager.dispatchMediaKeyEvent(down)
            audioManager.dispatchMediaKeyEvent(up)
        }
    }

    fun openOrDismissNotification(context: Context, item: NotifItem) {
        val intent = item.contentIntent
        if (intent == null) {
            removeNotification(item.key)
            return
        }
        val opened = runCatching { intent.send() }.isSuccess
        if (!opened) removeNotification(item.key)
    }
}
