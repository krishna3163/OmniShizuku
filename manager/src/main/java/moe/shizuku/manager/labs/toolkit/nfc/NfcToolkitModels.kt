// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.nfc

import androidx.compose.runtime.Immutable

/**
 * Hardware and OS readiness state for read-only NFC tag inspection.
 */
enum class NfcAdapterState {
    UNSUPPORTED,
    DISABLED,
    READY,
    SCANNING,
}

/**
 * Normalized NFC Forum NDEF record view for safe, read-only display.
 */
@Immutable
sealed interface NfcNdefRecordInfo {
    val tnfLabel: String
    val byteSize: Int

    @Immutable
    data class WellKnownText(
        val languageCode: String,
        val text: String,
        override val byteSize: Int,
        override val tnfLabel: String = "Well-Known Text (RTD_TEXT)",
    ) : NfcNdefRecordInfo

    @Immutable
    data class WellKnownUri(
        val uri: String,
        override val byteSize: Int,
        override val tnfLabel: String = "Well-Known URI (RTD_URI)",
    ) : NfcNdefRecordInfo

    @Immutable
    data class Mime(
        val mimeType: String,
        val preview: String,
        override val byteSize: Int,
        override val tnfLabel: String = "MIME Media",
    ) : NfcNdefRecordInfo

    @Immutable
    data class External(
        val typeName: String,
        val previewHex: String,
        override val byteSize: Int,
        override val tnfLabel: String = "External Type",
    ) : NfcNdefRecordInfo

    @Immutable
    data class Raw(
        override val tnfLabel: String,
        val typeHex: String,
        val payloadHex: String,
        override val byteSize: Int,
    ) : NfcNdefRecordInfo
}

/**
 * Immutable snapshot of a single read-only NFC tag scan.
 */
@Immutable
data class NfcTagSnapshot(
    val uidHex: String,
    val detectedAtMs: Long,
    val technologies: List<String>,
    val ndefType: String? = null,
    val ndefMaxSizeBytes: Int? = null,
    val isNdefWritable: Boolean? = null,
    val isNdefReadOnlySupported: Boolean? = null,
    val records: List<NfcNdefRecordInfo> = emptyList(),
    val diagnosticNote: String? = null,
)

/**
 * UI state holder for [NfcToolkitScreen].
 */
@Immutable
data class NfcReaderUiState(
    val adapterState: NfcAdapterState = NfcAdapterState.UNSUPPORTED,
    val activeTag: NfcTagSnapshot? = null,
    val history: List<NfcTagSnapshot> = emptyList(),
    val playPlatformSound: Boolean = true,
    val statusMessage: String? = null,
)
