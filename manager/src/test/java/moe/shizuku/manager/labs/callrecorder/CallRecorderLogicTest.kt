package moe.shizuku.manager.labs.callrecorder

import kotlinx.serialization.json.Json
import moe.shizuku.manager.labs.callrecorder.data.local.RecordingStorageManager
import moe.shizuku.manager.labs.callrecorder.detection.CallDetectionManager
import moe.shizuku.manager.labs.callrecorder.detection.CallDetectionManager.RawTelephonyState
import moe.shizuku.manager.labs.callrecorder.domain.model.AudioQualityPreset
import moe.shizuku.manager.labs.callrecorder.domain.model.AudioSourceOption
import moe.shizuku.manager.labs.callrecorder.domain.model.CallDetectionState
import moe.shizuku.manager.labs.callrecorder.domain.model.CallDirection
import moe.shizuku.manager.labs.callrecorder.domain.model.CallRecordEntry
import moe.shizuku.manager.labs.callrecorder.domain.model.FileNamingTemplate
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingFormat
import moe.shizuku.manager.labs.callrecorder.domain.model.RecordingSettings
import moe.shizuku.manager.labs.callrecorder.domain.model.RetentionPolicy
import moe.shizuku.manager.labs.callrecorder.permissions.RecordingPermissionManager
import moe.shizuku.manager.labs.callrecorder.ui.components.formatDuration
import moe.shizuku.manager.labs.callrecorder.ui.components.formatFileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CallRecorderLogicTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Before
    fun setup() {
        CallDetectionManager.reset()
    }

    @Test
    fun incomingCallLifecycleDetectsStartAndEnd() {
        val r1 = CallDetectionManager.onRawStateChanged(RawTelephonyState.RINGING, "555-0100", 1_000L)
        assertTrue(r1.newState is CallDetectionState.Ringing)
        assertNull(r1.callStarted)
        assertFalse(r1.callEnded)

        val r2 = CallDetectionManager.onRawStateChanged(RawTelephonyState.OFFHOOK, null, 2_000L)
        assertEquals(CallDirection.INCOMING, r2.callStarted)
        assertTrue(r2.newState is CallDetectionState.Active)
        assertEquals("555-0100", (r2.newState as CallDetectionState.Active).label)

        val r3 = CallDetectionManager.onRawStateChanged(RawTelephonyState.IDLE, null, 10_000L)
        assertTrue(r3.callEnded)
        assertTrue(r3.newState is CallDetectionState.Idle)
    }

    @Test
    fun outgoingCallLifecycleTransitionsIdleToOffhookToIdle() {
        val r1 = CallDetectionManager.onRawStateChanged(RawTelephonyState.OFFHOOK, "555-0200", 5_000L)
        assertEquals(CallDirection.OUTGOING, r1.callStarted)
        assertTrue(r1.newState is CallDetectionState.Active)

        // Duplicate OFFHOOK should not re-trigger callStarted
        val dup = CallDetectionManager.onRawStateChanged(RawTelephonyState.OFFHOOK, "555-0200", 6_000L)
        assertNull(dup.callStarted)
        assertFalse(dup.callEnded)

        val end = CallDetectionManager.onRawStateChanged(RawTelephonyState.IDLE, null, 20_000L)
        assertTrue(end.callEnded)
    }

    @Test
    fun opusFallsBackToAacBelowApi29() {
        assertFalse(RecordingFormat.OPUS_OGG.isSupportedOnApi(28))
        assertEquals(RecordingFormat.AAC_M4A, RecordingFormat.OPUS_OGG.resolveSupported(28))
        assertTrue(RecordingFormat.OPUS_OGG.isSupportedOnApi(29))
        assertEquals(RecordingFormat.OPUS_OGG, RecordingFormat.OPUS_OGG.resolveSupported(34))
    }

    @Test
    fun coreReadinessEnforcesConsentAndMicrophone() {
        assertNotNull(RecordingPermissionManager.evaluateCoreReadiness(hasRecordAudio = false, consentAcknowledged = false))
        assertNotNull(RecordingPermissionManager.evaluateCoreReadiness(hasRecordAudio = true, consentAcknowledged = false))
        assertNotNull(RecordingPermissionManager.evaluateCoreReadiness(hasRecordAudio = false, consentAcknowledged = true))
        assertNull(RecordingPermissionManager.evaluateCoreReadiness(hasRecordAudio = true, consentAcknowledged = true))
    }

    @Test
    fun filenameFormatterAndTitleSanitizerRemoveIllegalChars() {
        val name = RecordingStorageManager.buildBaseFileName(
            template = FileNamingTemplate.DATE_DIRECTION,
            direction = CallDirection.INCOMING,
            timestampMs = 1_700_000_000_000L
        )
        assertTrue(name.endsWith("_incoming"))
        assertFalse(name.contains(" "))
        assertFalse(name.contains("/"))

        val cleaned = RecordingStorageManager.sanitizeTitle("  Client:/Call*? <1>  ")
        assertEquals("Client Call 1", cleaned)
    }

    @Test
    fun settingsAndEntrySerializeCleanly() {
        val settings = RecordingSettings(
            format = RecordingFormat.OPUS_OGG,
            quality = AudioQualityPreset.HIGH,
            audioSource = AudioSourceOption.MIC,
            autoRecordEnabled = false,
            retentionPolicy = RetentionPolicy.DAYS_30,
            consentAcknowledged = true
        )
        val decodedSettings = json.decodeFromString(
            RecordingSettings.serializer(),
            json.encodeToString(RecordingSettings.serializer(), settings)
        )
        assertEquals(settings, decodedSettings)

        val entry = CallRecordEntry(
            id = "rec-1",
            title = "Manual · Test",
            fileName = "20261217_120000_manual.m4a",
            filePath = "/tmp/20261217_120000_manual.m4a",
            direction = CallDirection.MANUAL,
            createdAtMs = 1_700_000_000_000L,
            durationMs = 65_000L,
            sizeBytes = 512_000L,
            format = RecordingFormat.AAC_M4A,
            audioSource = AudioSourceOption.VOICE_COMMUNICATION,
            sampleRateHz = 32_000,
            bitRateBps = 64_000
        )
        val decodedEntry = json.decodeFromString(
            CallRecordEntry.serializer(),
            json.encodeToString(CallRecordEntry.serializer(), entry)
        )
        assertEquals(entry, decodedEntry)
    }

    @Test
    fun formattingHelpersProduceReadableOutputs() {
        assertEquals("00:00", formatDuration(0L))
        assertEquals("01:05", formatDuration(65_000L))
        assertEquals("1:01:05", formatDuration(3_665_000L))

        assertEquals("512 B", formatFileSize(512L))
        assertEquals("2 KB", formatFileSize(2048L))
        assertEquals("1.5 MB", formatFileSize((1.5 * 1024 * 1024).toLong()))
    }
}
