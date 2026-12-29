// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.toolkit.ipp

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Single-request, bounded-memory IPP/1.1 client for authorized local printer diagnostics.
 */
class IppDiagnosticsEngine {

    private val executor = Executors.newSingleThreadExecutor()
    private val inFlight = AtomicBoolean(false)

    private val _state = MutableStateFlow(IppToolkitState())
    val state: StateFlow<IppToolkitState> = _state.asStateFlow()

    fun queryCapabilities(
        hostInput: String,
        portInput: String,
        pathInput: String,
        useTls: Boolean,
    ): Boolean {
        val printerUri = IppCodec.buildPrinterUri(hostInput, portInput, pathInput, useTls).getOrElse { err ->
            _state.update { it.copy(errorMessage = err.message ?: "Invalid printer endpoint.") }
            return false
        }
        val payload = IppCodec.encodeGetPrinterAttributesRequest(printerUri)
        return executeIppPost(
            printerUri = printerUri,
            payload = payload,
            busyLabel = "Querying printer attributes...",
        ) { responseBytes, elapsedMs ->
            val parsed = IppCodec.parseIppResponse(printerUri, responseBytes, elapsedMs)
                .getOrElse { err ->
                    _state.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = "Invalid IPP response",
                            errorMessage = err.message ?: "Could not parse IPP attributes."
                        )
                    }
                    return@executeIppPost
                }
            _state.update {
                it.copy(
                    isBusy = false,
                    capabilities = parsed,
                    statusMessage = "${parsed.statusLabel} · ${parsed.responseTimeMs} ms",
                    errorMessage = null
                )
            }
        }
    }

    fun sendTestPage(
        hostInput: String,
        portInput: String,
        pathInput: String,
        useTls: Boolean,
        plainTextBody: String,
    ): Boolean {
        val printerUri = IppCodec.buildPrinterUri(hostInput, portInput, pathInput, useTls).getOrElse { err ->
            _state.update { it.copy(errorMessage = err.message ?: "Invalid printer endpoint.") }
            return false
        }
        val payload = IppCodec.encodePrintJobRequest(
            printerUri = printerUri,
            jobName = "OmniShizuku Test Page",
            plainTextBody = plainTextBody,
        ).getOrElse { err ->
            _state.update { it.copy(errorMessage = err.message ?: "Invalid test page.") }
            return false
        }
        return executeIppPost(
            printerUri = printerUri,
            payload = payload,
            busyLabel = "Submitting plain-text test page...",
        ) { responseBytes, elapsedMs ->
            val parsed = IppCodec.parseIppResponse(printerUri, responseBytes, elapsedMs)
                .getOrElse { err ->
                    _state.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = "Print response error",
                            errorMessage = err.message ?: "Could not parse Print-Job response."
                        )
                    }
                    return@executeIppPost
                }
            _state.update {
                it.copy(
                    isBusy = false,
                    lastTestPageStatus = "${parsed.statusLabel} (${parsed.responseTimeMs} ms)",
                    statusMessage = "Test page response: ${parsed.statusLabel}",
                    errorMessage = null
                )
            }
        }
    }

    private fun executeIppPost(
        printerUri: String,
        payload: ByteArray,
        busyLabel: String,
        onSuccess: (ByteArray, Long) -> Unit,
    ): Boolean {
        if (executor.isShutdown) {
            _state.update { it.copy(errorMessage = "IPP diagnostics engine is closed.") }
            return false
        }
        if (!inFlight.compareAndSet(false, true)) {
            _state.update { it.copy(errorMessage = "Wait for the current IPP request to finish.") }
            return false
        }
        _state.update {
            it.copy(
                isBusy = true,
                statusMessage = busyLabel,
                errorMessage = null
            )
        }
        val httpUrl = IppCodec.toHttpUrl(printerUri)
        executor.execute {
            val startNs = System.nanoTime()
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(httpUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    instanceFollowRedirects = false
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("Content-Type", "application/ipp")
                    setRequestProperty("Accept", "application/ipp")
                    setFixedLengthStreamingMode(payload.size)
                }
                connection.outputStream.use { it.write(payload) }
                val responseCode = connection.responseCode
                val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
                val bytes = stream?.use(::readBoundedBytes) ?: ByteArray(0)
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                if (responseCode !in 200..299 && bytes.size < 8) {
                    _state.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = "HTTP $responseCode",
                            errorMessage = "Printer returned HTTP $responseCode without an IPP body."
                        )
                    }
                    return@execute
                }
                onSuccess(bytes, elapsedMs)
            } catch (e: IOException) {
                _state.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Connection failed",
                        errorMessage = e.message?.takeIf { msg -> msg.isNotBlank() } ?: "Could not reach printer."
                    )
                }
            } catch (_: SecurityException) {
                _state.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Permission denied",
                        errorMessage = "Network permission is required for IPP requests."
                    )
                }
            } finally {
                connection?.disconnect()
                inFlight.set(false)
            }
        }
        return true
    }

    private fun readBoundedBytes(stream: java.io.InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4_096)
        var total = 0
        while (total < IppCodec.MAX_RESPONSE_BYTES) {
            val read = stream.read(buffer, 0, minOf(buffer.size, IppCodec.MAX_RESPONSE_BYTES - total))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    fun release() {
        executor.shutdown()
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 3_000
        private const val READ_TIMEOUT_MS = 5_000
    }
}
