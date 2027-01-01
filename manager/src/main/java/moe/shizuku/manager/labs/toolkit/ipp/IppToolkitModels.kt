// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.ipp

import androidx.compose.runtime.Immutable

/**
 * Validated target endpoint for an RFC 8010/8011 IPP printer check.
 */
@Immutable
data class IppPrinterTarget(
    val host: String,
    val port: Int = IppCodec.DEFAULT_PORT,
    val resourcePath: String = IppCodec.DEFAULT_PATH,
    val useTls: Boolean = false,
)

/**
 * Parsed read-only printer capabilities returned by `Get-Printer-Attributes`.
 */
@Immutable
data class IppPrinterCapabilities(
    val printerUri: String,
    val ippVersion: String,
    val statusCode: Int,
    val statusLabel: String,
    val printerName: String? = null,
    val makeAndModel: String? = null,
    val stateLabel: String = "Unknown",
    val stateReasons: List<String> = emptyList(),
    val supportedMimeTypes: List<String> = emptyList(),
    val isAcceptingJobs: Boolean? = null,
    val responseTimeMs: Long = 0L,
)

/**
 * UI-observable state for [IppToolkitScreen].
 */
@Immutable
data class IppToolkitState(
    val isBusy: Boolean = false,
    val capabilities: IppPrinterCapabilities? = null,
    val lastTestPageStatus: String? = null,
    val statusMessage: String = "Ready",
    val errorMessage: String? = null,
)
