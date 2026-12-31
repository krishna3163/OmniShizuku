// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.common

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.core.content.ContextCompat
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Tracks active per-app media audioSessionIds (> 0) so SoundMaster, Bass Booster, and
 * Volume Booster attach to deep_buffer / offload / per-app sessions in addition to session 0.
 */
object AudioSessionTracker {
    private val started = AtomicBoolean(false)
    private val broadcastSessions = CopyOnWriteArraySet<Int>()
    private val discoveredSessions = CopyOnWriteArraySet<Int>()
    private val listeners = CopyOnWriteArraySet<(Set<Int>) -> Unit>()
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val refreshScheduled = AtomicBoolean(false)
    @Volatile private var lastRefreshMs = 0L
    private const val MIN_REFRESH_INTERVAL_MS = 1500L

    @Volatile
    private var appContext: Context? = null

    private val trackRowRegex = Regex(
        """^\s*(?:[A-Z]\s+)?\d+\s+yes\s+(\d+)\s+(\d+)\s+\d+\s+[A-Z]\s+0x[0-9a-fA-F]+\s+[0-9a-fA-F]+\s+[0-9a-fA-F]+\s+\d+\s+(\d+)\s+(\d+)\b"""
    )

    fun ensureStarted(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (!started.compareAndSet(false, true)) return

        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                intent ?: return
                val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
                if (sessionId <= 0) return
                val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)
                if (pkg == ctx.packageName) return

                when (intent.action) {
                    AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                        if (broadcastSessions.add(sessionId)) notifyListeners()
                    }
                    AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                        val removedBroadcast = broadcastSessions.remove(sessionId)
                        val removedDiscovered = discoveredSessions.remove(sessionId)
                        if (removedBroadcast || removedDiscovered) notifyListeners()
                    }
                }
            }
        }
        ContextCompat.registerReceiver(ctx, receiver, filter, ContextCompat.RECEIVER_EXPORTED)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.registerAudioPlaybackCallback(
                object : AudioManager.AudioPlaybackCallback() {
                    override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                        val hasMedia = configs.orEmpty().any {
                            it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA ||
                                it.audioAttributes.contentType == AudioAttributes.CONTENT_TYPE_MUSIC ||
                                it.audioAttributes.contentType == AudioAttributes.CONTENT_TYPE_MOVIE
                        }
                        if (hasMedia || discoveredSessions.isNotEmpty()) {
                            scheduleRefresh()
                        }
                    }
                },
                mainHandler
            )
        }

        scheduleRefresh()
    }

    fun registerListener(listener: (Set<Int>) -> Unit) {
        listeners.add(listener)
    }

    fun currentSessions(): Set<Int> {
        val merged = HashSet<Int>(broadcastSessions.size + discoveredSessions.size)
        merged.addAll(broadcastSessions)
        merged.addAll(discoveredSessions)
        return merged
    }

    fun refreshNow(context: Context) {
        ensureStarted(context)
        scheduleRefresh()
    }

    private fun scheduleRefresh() {
        val ctx = appContext ?: return
        // Zero background work/battery when no audio DSP engine is currently active
        if (AudioEffectOwnershipCoordinator.activeOwner.value == AudioEffectOwnershipCoordinator.Owner.NONE) return
        val now = System.currentTimeMillis()
        if (now - lastRefreshMs < MIN_REFRESH_INTERVAL_MS) return
        if (!refreshScheduled.compareAndSet(false, true)) return
        lastRefreshMs = now
        executor.execute {
            try {
                val found = queryActiveMediaSessions(ctx)
                if (found != null && found != discoveredSessions) {
                    discoveredSessions.clear()
                    discoveredSessions.addAll(found)
                    notifyListeners()
                }
            } finally {
                refreshScheduled.set(false)
            }
        }
    }

    private fun queryActiveMediaSessions(context: Context): Set<Int>? {
        val dumpText = readAudioFlingerDump(context) ?: return null
        val myPid = Process.myPid()
        val found = HashSet<Int>()
        for (line in dumpText.lineSequence()) {
            val match = trackRowRegex.find(line) ?: continue
            val pid = match.groupValues[1].toIntOrNull() ?: continue
            val sessionId = match.groupValues[2].toIntOrNull() ?: continue
            val streamType = match.groupValues[3].toIntOrNull() ?: -1
            val usage = match.groupValues[4].toIntOrNull() ?: -1
            if (sessionId <= 0 || pid == myPid) continue
            if (streamType == AudioManager.STREAM_MUSIC || usage == AudioAttributes.USAGE_MEDIA) {
                found.add(sessionId)
            }
        }
        return found
    }

    private fun readAudioFlingerDump(context: Context): String? {
        val hasDump = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.DUMP
        ) == PackageManager.PERMISSION_GRANTED
        if (hasDump) {
            val direct = runCatching {
                val proc = Runtime.getRuntime().exec(arrayOf("dumpsys", "media.audio_flinger"))
                val text = proc.inputStream.bufferedReader().use { it.readText() }
                proc.waitFor()
                text
            }.getOrNull()
            if (!direct.isNullOrBlank()) return direct
        }
        if (LabsShellHelper.hasShizukuPermission()) {
            val res = LabsShellHelper.execShell("dumpsys media.audio_flinger", timeoutSeconds = 3L)
            if (res.success && res.stdout.isNotBlank()) return res.stdout
        }
        return null
    }

    private fun notifyListeners() {
        val snapshot = currentSessions()
        for (listener in listeners) {
            runCatching { listener(snapshot) }
        }
    }
}
