package moe.shizuku.manager.essentials.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Real NotificationListenerService feeding Dynamic Island (#1726 smallIcon, #1740/#1711 key cleanup,
 * #1817 chronometer/timers), MediaSession playback controls, Screen Capture detection (Smart Pixels),
 * and Notification Edge Lighting.
 */
class EssentialsNotificationListener : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private val handler = Handler(Looper.getMainLooper())

    private val activeSessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            updateActiveMedia(controllers.orEmpty())
        }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        runCatching {
            val msm = getSystemService(MediaSessionManager::class.java)
            mediaSessionManager = msm
            val cn = ComponentName(this, EssentialsNotificationListener::class.java)
            msm?.addOnActiveSessionsChangedListener(activeSessionsListener, cn, handler)
            updateActiveMedia(msm?.getActiveSessions(cn).orEmpty())
        }
        runCatching {
            activeNotifications?.forEach { publishNotification(it, notifyEdge = false) }
        }
        Log.i(TAG, "EssentialsNotificationListener connected")
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(activeSessionsListener) }
        IslandStateStore.clearNotifications()
        IslandStateStore.updateMedia(null)
        EssentialsAccessibilityService.setScreenCaptureActive(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        publishNotification(sbn, notifyEdge = true)
        refreshScreenCaptureState()
        refreshMediaSnapshot()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        // #1740 / #1711: always remove by exact key so dismissed notifications never linger.
        IslandStateStore.removeNotification(sbn.key)
        refreshScreenCaptureState()
        refreshMediaSnapshot()
    }

    private fun publishNotification(sbn: StatusBarNotification, notifyEdge: Boolean) {
        val n = sbn.notification ?: return
        val pkg = sbn.packageName.orEmpty()
        val extras = n.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val appName = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)

        val isChronometer = extras?.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false) == true ||
            n.category == Notification.CATEGORY_STOPWATCH ||
            n.category == Notification.CATEGORY_ALARM
        val isOngoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isMediaStyle = extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true ||
            n.category == Notification.CATEGORY_TRANSPORT

        if (pkg != packageName && !isMediaStyle) {
            IslandStateStore.upsertNotification(
                IslandStateStore.NotifItem(
                    key = sbn.key,
                    packageName = pkg,
                    appName = appName,
                    title = title,
                    text = text,
                    smallIcon = runCatching { n.smallIcon }.getOrNull(), // #1726
                    isOngoing = isOngoing,
                    isChronometer = isChronometer,
                    baseElapsedMs = n.`when`,
                    contentIntent = n.contentIntent,
                    postTimeMs = sbn.postTime,
                )
            )
        }

        if (notifyEdge && pkg != packageName) {
            val isSilent = (n.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0 &&
                currentRankingSafeImportance(sbn.key) <= android.app.NotificationManager.IMPORTANCE_LOW
            val accent = n.color.takeIf { it != Notification.COLOR_DEFAULT && it != 0 }
            EssentialsAccessibilityService.notifyNotificationPosted(
                packageName = pkg,
                isSilent = isSilent,
                isOngoingOrMedia = isOngoing || isMediaStyle,
                accentColor = accent,
            )
        }
    }

    private fun currentRankingSafeImportance(key: String): Int = runCatching {
        val ranking = Ranking()
        if (currentRanking.getRanking(key, ranking)) ranking.importance
        else android.app.NotificationManager.IMPORTANCE_DEFAULT
    }.getOrDefault(android.app.NotificationManager.IMPORTANCE_DEFAULT)

    private fun refreshScreenCaptureState() {
        val casting = runCatching {
            activeNotifications.orEmpty().any { sbn ->
                val p = sbn.packageName.orEmpty().lowercase()
                val title = sbn.notification?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.lowercase().orEmpty()
                (sbn.notification?.flags?.and(Notification.FLAG_ONGOING_EVENT) ?: 0) != 0 && (
                    p.contains("screenrec") || p.contains("recorder") || p.contains("cast") ||
                        title.contains("recording screen") || title.contains("casting") || title.contains("mirroring")
                    )
            }
        }.getOrDefault(false)
        EssentialsAccessibilityService.setScreenCaptureActive(casting)
    }

    private fun refreshMediaSnapshot() {
        val cn = ComponentName(this, EssentialsNotificationListener::class.java)
        val sessions = runCatching { mediaSessionManager?.getActiveSessions(cn).orEmpty() }.getOrDefault(emptyList())
        updateActiveMedia(sessions)
    }

    private fun updateActiveMedia(controllers: List<MediaController>) {
        val active = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull { it.metadata != null }

        if (active == null) {
            IslandStateStore.updateMedia(null)
            return
        }
        val meta = active.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        if (title.isBlank()) {
            IslandStateStore.updateMedia(null)
            return
        }
        IslandStateStore.updateMedia(
            IslandStateStore.MediaItem(
                packageName = active.packageName,
                title = title,
                artist = artist,
                isPlaying = active.playbackState?.state == PlaybackState.STATE_PLAYING,
                token = active.sessionToken,
            )
        )
    }

    companion object {
        private const val TAG = "EssentialsNotifListener"

        @Volatile
        private var instance: EssentialsNotificationListener? = null

        fun isConnected(): Boolean = instance != null
    }
}
