package moe.shizuku.manager.callrecorder

import android.media.MediaRecorder
import org.junit.Assert.assertEquals
import org.junit.Test

class CallRecorderModelTest {

    @Test
    fun mapsRecordingFormatWithSafeFallback() {
        assertEquals(CallRecorderFormat.M4A, CallRecorderFormat.fromKey("M4A"))
        assertEquals(CallRecorderFormat.THREE_GP, CallRecorderFormat.fromKey("three_gp"))
        assertEquals(CallRecorderFormat.MP4, CallRecorderFormat.fromKey("mp4"))

        // Unknown or null format falls back to M4A
        assertEquals(CallRecorderFormat.M4A, CallRecorderFormat.fromKey(null))
        assertEquals(CallRecorderFormat.M4A, CallRecorderFormat.fromKey("unknown"))
    }

    @Test
    fun verifiesRecordingFormatEncodersAndContainers() {
        assertEquals("m4a", CallRecorderFormat.M4A.ext)
        assertEquals(MediaRecorder.OutputFormat.MPEG_4, CallRecorderFormat.M4A.outputFormat)
        assertEquals(MediaRecorder.AudioEncoder.AAC, CallRecorderFormat.M4A.encoder)

        assertEquals("3gp", CallRecorderFormat.THREE_GP.ext)
        assertEquals(MediaRecorder.OutputFormat.THREE_GPP, CallRecorderFormat.THREE_GP.outputFormat)
        assertEquals(MediaRecorder.AudioEncoder.AMR_NB, CallRecorderFormat.THREE_GP.encoder)

        assertEquals("mp4", CallRecorderFormat.MP4.ext)
        assertEquals(MediaRecorder.OutputFormat.MPEG_4, CallRecorderFormat.MP4.outputFormat)
        assertEquals(MediaRecorder.AudioEncoder.AAC, CallRecorderFormat.MP4.encoder)
    }

    @Test
    fun verifiesCallDirectionEnumValues() {
        assertEquals(
            listOf(CallDirection.INCOMING, CallDirection.OUTGOING, CallDirection.UNKNOWN),
            CallDirection.entries
        )
    }
}
