package moe.shizuku.manager.essentials.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EssentialsServiceLogicTest {

    @Before
    fun setUp() {
        EssentialsHealth.lastScreenOffElapsedMs = 0L
        EssentialsHealth.lastScreenOnElapsedMs = 0L
        IslandStateStore.clearNotifications()
        IslandStateStore.updateMedia(null)
    }

    // --- Essentials #1899: screen-off wake window for Edge Lighting ---

    @Test
    fun screenOffWindow_nonInteractiveAlwaysTrue() {
        assertTrue(EssentialsHealth.isScreenOffOrWithinWakeWindow(isInteractive = false, nowElapsedMs = 10_000L))
    }

    @Test
    fun screenOffWindow_interactiveWithoutScreenOffHistory_false() {
        assertFalse(EssentialsHealth.isScreenOffOrWithinWakeWindow(isInteractive = true, nowElapsedMs = 10_000L))
    }

    @Test
    fun screenOffWindow_interactiveWithinWakeWindow_true() {
        EssentialsHealth.lastScreenOffElapsedMs = 5_000L
        EssentialsHealth.lastScreenOnElapsedMs = 9_000L
        assertTrue(
            EssentialsHealth.isScreenOffOrWithinWakeWindow(
                isInteractive = true,
                nowElapsedMs = 10_500L,
                windowMs = 2500L,
            )
        )
    }

    @Test
    fun screenOffWindow_interactiveAfterWindowExpired_false() {
        EssentialsHealth.lastScreenOffElapsedMs = 5_000L
        EssentialsHealth.lastScreenOnElapsedMs = 9_000L
        assertFalse(
            EssentialsHealth.isScreenOffOrWithinWakeWindow(
                isInteractive = true,
                nowElapsedMs = 12_000L,
                windowMs = 2500L,
            )
        )
    }

    // --- Essentials #1740 / #1711 / #1817: IslandStateStore keyed lifecycle ---

    private fun notif(key: String, title: String, postTime: Long, chrono: Boolean = false) =
        IslandStateStore.NotifItem(
            key = key,
            packageName = "com.example.app",
            appName = "Example",
            title = title,
            text = "Body",
            smallIcon = null,
            isOngoing = chrono,
            isChronometer = chrono,
            baseElapsedMs = postTime,
            contentIntent = null,
            postTimeMs = postTime,
        )

    @Test
    fun islandStore_upsertSameKeyReplacesInPlace() {
        IslandStateStore.upsertNotification(notif("k1", "First", 100L))
        IslandStateStore.upsertNotification(notif("k1", "Updated", 200L))

        val list = IslandStateStore.state.value.notifications
        assertEquals(1, list.size)
        assertEquals("Updated", list.first().title)
    }

    @Test
    fun islandStore_removeNotificationClearsStaleEntryAndTimer() {
        IslandStateStore.upsertNotification(notif("timer1", "05:00", 100L, chrono = true))
        assertEquals("timer1", IslandStateStore.state.value.activeTimer?.key)

        IslandStateStore.removeNotification("timer1")
        assertTrue(IslandStateStore.state.value.notifications.isEmpty())
        assertNull(IslandStateStore.state.value.activeTimer)
    }

    @Test
    fun islandStore_capsToMaxNotificationsEvictingOldest() {
        for (i in 1..8) {
            IslandStateStore.upsertNotification(notif("k$i", "T$i", i.toLong() * 100L))
        }
        val keys = IslandStateStore.state.value.notifications.map { it.key }
        assertEquals(IslandStateStore.MAX_NOTIFICATIONS, keys.size)
        assertFalse(keys.contains("k1"))
        assertFalse(keys.contains("k2"))
        assertTrue(keys.contains("k8"))
    }
}
