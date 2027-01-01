// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.nfc

import android.app.Activity
import android.content.Context
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.os.Handler
import android.os.Looper
import java.nio.charset.StandardCharsets
import java.util.Arrays
import java.util.concurrent.atomic.AtomicLong

/**
 * Lifecycle-safe, strictly read-only wrapper around [NfcAdapter.enableReaderMode].
 *
 * Design guards:
 * - Uses a monotonic session token so late binder callbacks after [stop] are ignored.
 * - Never calls `Ndef.writeNdefMessage`, `transceive`, or card-emulation APIs.
 * - Dispatches immutable [NfcTagSnapshot] objects on the main thread.
 */
class NfcReaderEngine(context: Context) {

    private val adapter: NfcAdapter? = NfcAdapter.getDefaultAdapter(context.applicationContext)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionToken = AtomicLong(0L)

    @Volatile
    private var activeActivity: Activity? = null

    fun currentAdapterState(): NfcAdapterState {
        val nfc = adapter ?: return NfcAdapterState.UNSUPPORTED
        return if (nfc.isEnabled) NfcAdapterState.READY else NfcAdapterState.DISABLED
    }

    fun start(
        activity: Activity,
        playPlatformSound: Boolean,
        onTagRead: (NfcTagSnapshot) -> Unit,
        onError: (String) -> Unit,
    ): NfcAdapterState {
        val nfc = adapter ?: return NfcAdapterState.UNSUPPORTED
        if (!nfc.isEnabled) return NfcAdapterState.DISABLED

        stop()
        val token = sessionToken.incrementAndGet()
        activeActivity = activity

        var flags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V or
            NfcAdapter.FLAG_READER_NFC_BARCODE
        if (!playPlatformSound) {
            flags = flags or NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
        }

        val callback = NfcAdapter.ReaderCallback { tag ->
            if (sessionToken.get() != token) return@ReaderCallback
            val snapshot = readTagSnapshot(tag)
            mainHandler.post {
                if (sessionToken.get() == token) {
                    onTagRead(snapshot)
                }
            }
        }

        return runCatching {
            nfc.enableReaderMode(activity, callback, flags, null)
            NfcAdapterState.SCANNING
        }.getOrElse { error ->
            activeActivity = null
            sessionToken.incrementAndGet()
            onError(error.message ?: "Unable to start NFC reader mode.")
            currentAdapterState()
        }
    }

    fun stop() {
        sessionToken.incrementAndGet()
        val activity = activeActivity
        activeActivity = null
        val nfc = adapter
        if (activity != null && nfc != null) {
            runCatching { nfc.disableReaderMode(activity) }
        }
    }

    private fun readTagSnapshot(tag: Tag): NfcTagSnapshot {
        val uidHex = NfcTagCodec.formatUidHex(tag.id)
        val techs = NfcTagCodec.normalizeTechNames(tag.techList)
        val ndef = runCatching { Ndef.get(tag) }.getOrNull()

        var ndefType: String? = null
        var maxSize: Int? = null
        var isWritable: Boolean? = null
        var canMakeReadOnly: Boolean? = null
        var records: List<NfcNdefRecordInfo> = emptyList()
        var diagnosticNote: String? = null

        if (ndef != null) {
            ndefType = ndef.type?.takeIf { it.isNotBlank() }
            maxSize = ndef.maxSize.takeIf { it > 0 }
            isWritable = ndef.isWritable
            canMakeReadOnly = ndef.canMakeReadOnly()

            val cachedMessage = runCatching { ndef.cachedNdefMessage }.getOrNull()
            if (cachedMessage != null) {
                records = cachedMessage.records.map(::mapNdefRecord)
            } else {
                diagnosticNote = "Tag supports NDEF, but no cached NDEF message was exposed."
            }
        }

        return NfcTagSnapshot(
            uidHex = uidHex,
            detectedAtMs = System.currentTimeMillis(),
            technologies = techs,
            ndefType = ndefType,
            ndefMaxSizeBytes = maxSize,
            isNdefWritable = isWritable,
            isNdefReadOnlySupported = canMakeReadOnly,
            records = records,
            diagnosticNote = diagnosticNote,
        )
    }

    private fun mapNdefRecord(record: NdefRecord): NfcNdefRecordInfo {
        val payload = record.payload ?: ByteArray(0)
        val byteSize = payload.size
        return when (record.tnf) {
            NdefRecord.TNF_WELL_KNOWN -> when {
                Arrays.equals(record.type, NdefRecord.RTD_TEXT) -> {
                    val decoded = NfcTagCodec.decodeWellKnownTextPayload(payload)
                    if (decoded != null) {
                        NfcNdefRecordInfo.WellKnownText(
                            languageCode = decoded.first,
                            text = decoded.second,
                            byteSize = byteSize,
                        )
                    } else {
                        NfcNdefRecordInfo.Raw(
                            tnfLabel = "Well-Known Text (malformed)",
                            typeHex = NfcTagCodec.formatHexPreview(record.type),
                            payloadHex = NfcTagCodec.formatHexPreview(payload),
                            byteSize = byteSize,
                        )
                    }
                }
                Arrays.equals(record.type, NdefRecord.RTD_URI) -> {
                    val uri = NfcTagCodec.decodeWellKnownUriPayload(payload)
                    if (uri != null) {
                        NfcNdefRecordInfo.WellKnownUri(
                            uri = uri,
                            byteSize = byteSize,
                        )
                    } else {
                        NfcNdefRecordInfo.Raw(
                            tnfLabel = "Well-Known URI (malformed)",
                            typeHex = NfcTagCodec.formatHexPreview(record.type),
                            payloadHex = NfcTagCodec.formatHexPreview(payload),
                            byteSize = byteSize,
                        )
                    }
                }
                else -> NfcNdefRecordInfo.Raw(
                    tnfLabel = "Well-Known",
                    typeHex = NfcTagCodec.formatHexPreview(record.type),
                    payloadHex = NfcTagCodec.formatHexPreview(payload),
                    byteSize = byteSize,
                )
            }
            NdefRecord.TNF_MIME_MEDIA -> NfcNdefRecordInfo.Mime(
                mimeType = NfcTagCodec.sanitizeDisplayText(
                    String(record.type ?: ByteArray(0), StandardCharsets.US_ASCII),
                    maxLength = 128,
                ),
                preview = NfcTagCodec.decodeMimePreview(payload),
                byteSize = byteSize,
            )
            NdefRecord.TNF_EXTERNAL_TYPE -> NfcNdefRecordInfo.External(
                typeName = NfcTagCodec.sanitizeDisplayText(
                    String(record.type ?: ByteArray(0), StandardCharsets.UTF_8),
                    maxLength = 128,
                ),
                previewHex = NfcTagCodec.formatHexPreview(payload),
                byteSize = byteSize,
            )
            NdefRecord.TNF_EMPTY -> NfcNdefRecordInfo.Raw(
                tnfLabel = "Empty",
                typeHex = "(none)",
                payloadHex = "(empty)",
                byteSize = 0,
            )
            else -> NfcNdefRecordInfo.Raw(
                tnfLabel = "TNF ${record.tnf}",
                typeHex = NfcTagCodec.formatHexPreview(record.type),
                payloadHex = NfcTagCodec.formatHexPreview(payload),
                byteSize = byteSize,
            )
        }
    }

    companion object {
        const val MAX_HISTORY_ENTRIES = 25
    }
}
