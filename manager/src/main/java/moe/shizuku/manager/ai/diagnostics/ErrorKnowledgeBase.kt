package moe.shizuku.manager.ai.diagnostics

/**
 * Offline rule-based knowledge base providing instant, zero-latency diagnostics
 * even when no internet connection or AI provider is configured.
 */
object ErrorKnowledgeBase {
    fun lookup(error: StructuredError): DiagnosticExplanation {
        val (what, why, fixes, confidence) = when (error.category) {
            DiagnosticCategory.SIGNATURE_MISMATCH -> Quad(
                "The application could not be installed because its signing certificate conflicts with the version already on your device.",
                "Android requires updates to be signed by the exact same certificate as the currently installed app.",
                listOf(
                    FixRecommendation("Verify APK source", "Confirm the APK comes from the official developer or repository.", FixSafetyLevel.SAFE_MANUAL_ACTION),
                    FixRecommendation("Check signing certificate", "Compare the APK signature with the installed version before replacing it.", FixSafetyLevel.INFORMATIONAL),
                    FixRecommendation("Back up and reinstall manually", "Only if you trust the new package, back up app data first, uninstall the old version manually, then install the new APK.", FixSafetyLevel.POTENTIALLY_DESTRUCTIVE, "Uninstalling removes existing app data."),
                ),
                DiagnosticConfidence.HIGH,
            )
            DiagnosticCategory.INSUFFICIENT_STORAGE -> Quad(
                "The device does not have enough free storage space to complete the operation.",
                "Package installation and downloads require extra temporary space for extraction and verification.",
                listOf(
                    FixRecommendation("Free up storage", "Remove unused downloads, cached media, or large temporary files in Android Settings → Storage.", FixSafetyLevel.SAFE_MANUAL_ACTION),
                    FixRecommendation("Retry installation", "Once at least 500 MB–1 GB is free, retry the operation.", FixSafetyLevel.RETRY_OPERATION),
                ),
                DiagnosticConfidence.HIGH,
            )
            DiagnosticCategory.VERSION_CONFLICT -> Quad(
                "Installation was blocked because the package version is older than the installed version.",
                "Android prevents downgrading apps by default to avoid database or data corruption.",
                listOf(
                    FixRecommendation("Download the latest version", "Check if a newer build matches or exceeds your installed version.", FixSafetyLevel.SAFE_MANUAL_ACTION),
                    FixRecommendation("Check version requirements", "Only consider a downgrade if you explicitly intend to replace the app and accept data loss risk.", FixSafetyLevel.POTENTIALLY_DESTRUCTIVE, "Downgrading may break app data."),
                ),
                DiagnosticConfidence.HIGH,
            )
            DiagnosticCategory.INCOMPATIBLE_ANDROID_VERSION -> Quad(
                "This package or feature is not compatible with your current Android version or device SDK level.",
                "The package's minimum SDK requirement or target API constraints do not match your device.",
                listOf(
                    FixRecommendation("Check Android version", "Verify whether your device meets the module or APK's minimum Android version.", FixSafetyLevel.INFORMATIONAL),
                    FixRecommendation("Look for a compatible build", "Check the developer's releases for a legacy or matching ABI/SDK variant.", FixSafetyLevel.SAFE_MANUAL_ACTION),
                ),
                DiagnosticConfidence.HIGH,
            )
            DiagnosticCategory.INVALID_PACKAGE -> Quad(
                "The APK or archive appears corrupted, incomplete, missing split APKs, or built for an unsupported CPU architecture.",
                "Android's PackageInstaller could not parse the package manifest or match native libraries (ABI) to your device.",
                listOf(
                    FixRecommendation("Re-download the package", "An interrupted download frequently produces an invalid APK or ZIP.", FixSafetyLevel.RETRY_OPERATION),
                    FixRecommendation("Check ABI/split requirements", "Ensure you downloaded a universal APK or the matching arm64-v8a/armeabi-v7a split set.", FixSafetyLevel.SAFE_MANUAL_ACTION),
                ),
                DiagnosticConfidence.HIGH,
            )
            DiagnosticCategory.SHIZUKU_UNAVAILABLE -> Quad(
                "Shizuku is not currently running or reachable.",
                "Privileged operations require an active Shizuku binder service started via Wireless Debugging, ADB, or Root.",
                listOf(
                    FixRecommendation("Start Shizuku", "Open OmniShizuku's Home screen and start Shizuku via Wireless Debugging or ADB.", FixSafetyLevel.PERMISSION_ACTION),
                    FixRecommendation("Verify Wireless Debugging", "Ensure Developer Options and Wireless Debugging remain enabled.", FixSafetyLevel.SAFE_MANUAL_ACTION),
                ),
                DiagnosticConfidence.HIGH,
            )
            DiagnosticCategory.PERMISSION_DENIED -> Quad(
                "Access was denied because a required permission or authorization is missing.",
                "Android or Shizuku blocked the operation until the user grants the necessary privilege.",
                listOf(
                    FixRecommendation("Grant required permission", "Review Shizuku authorization and Android app permissions for this module.", FixSafetyLevel.PERMISSION_ACTION),
                    FixRecommendation("Check OEM restrictions", error.deviceContext.oemHint.ifBlank { "Some OEMs require extra toggles in Developer Options for USB/ADB security." }, FixSafetyLevel.SAFE_MANUAL_ACTION),
                ),
                DiagnosticConfidence.HIGH,
            )
            DiagnosticCategory.BINDER_FAILURE -> Quad(
                "Communication with the Shizuku or plugin binder service failed.",
                "The remote service may have stopped, crashed, or disconnected mid-operation.",
                listOf(
                    FixRecommendation("Restart Shizuku service", "Restart Shizuku and retry the operation.", FixSafetyLevel.RETRY_OPERATION),
                ),
                DiagnosticConfidence.MEDIUM,
            )
            DiagnosticCategory.PROCESS_TIMEOUT -> Quad(
                "The operation took too long and timed out.",
                "A shell command, download, or service call did not respond within the allowed timeout window.",
                listOf(
                    FixRecommendation("Retry operation", "Transient system load or slow network often resolves on retry.", FixSafetyLevel.RETRY_OPERATION),
                    FixRecommendation("Check device load & network", "Confirm Shizuku is responsive and your network connection is stable.", FixSafetyLevel.SAFE_MANUAL_ACTION),
                ),
                DiagnosticConfidence.MEDIUM,
            )
            DiagnosticCategory.OPERATION_CANCELLED -> Quad(
                "The operation was cancelled before completion.",
                "Cancellation can be triggered by the user, screen navigation, or system lifecycle interruption.",
                listOf(
                    FixRecommendation("Retry if needed", "Re-run the action when you are ready to let it finish.", FixSafetyLevel.RETRY_OPERATION),
                ),
                DiagnosticConfidence.HIGH,
            )
            DiagnosticCategory.CHECKSUM_MISMATCH -> Quad(
                "The downloaded file failed SHA-256 integrity verification.",
                "The file may have been corrupted during transfer or changed on the remote server.",
                listOf(
                    FixRecommendation("Do not install unverified file", "Delete the corrupted download and re-fetch it from the trusted source.", FixSafetyLevel.SAFE_MANUAL_ACTION),
                    FixRecommendation("Retry download", "Download again over a stable connection.", FixSafetyLevel.RETRY_OPERATION),
                ),
                DiagnosticConfidence.HIGH,
            )
            DiagnosticCategory.DOWNLOAD_FAILURE, DiagnosticCategory.NETWORK_UNAVAILABLE -> Quad(
                "The download or network request could not be completed.",
                "This typically happens due to unstable connectivity, DNS failures, blocked hosts, or server outages.",
                listOf(
                    FixRecommendation("Check internet connection", "Switch between Wi-Fi and mobile data or verify VPN/firewall rules.", FixSafetyLevel.SAFE_MANUAL_ACTION),
                    FixRecommendation("Retry download", "Attempt the download again once connectivity is restored.", FixSafetyLevel.RETRY_OPERATION),
                ),
                DiagnosticConfidence.MEDIUM,
            )
            DiagnosticCategory.HTTP_ERROR -> {
                val code = error.httpStatus ?: 0
                val reason = when (code) {
                    401 -> "Authentication failed (invalid or missing token/API key)."
                    403 -> "Access was forbidden (insufficient permissions or blocked endpoint)."
                    404 -> "The requested file, model, or URL was not found."
                    429 -> "Rate limit exceeded; too many requests were sent in a short time."
                    in 500..599 -> "The remote server encountered an internal error."
                    else -> "The server returned HTTP error $code."
                }
                Quad(
                    reason,
                    "The remote API or download host rejected the request with HTTP $code.",
                    listOf(
                        FixRecommendation("Check credentials & URL", "Verify tokens/API keys and confirm the remote URL is still valid.", FixSafetyLevel.SAFE_MANUAL_ACTION),
                        FixRecommendation("Retry later", "If rate-limited (429) or experiencing server errors (5xx), wait briefly and retry.", FixSafetyLevel.RETRY_OPERATION),
                    ),
                    DiagnosticConfidence.HIGH,
                )
            }
            DiagnosticCategory.CONTRACT_MISMATCH, DiagnosticCategory.PLUGIN_INCOMPATIBLE -> Quad(
                "The plugin could not be loaded due to a version or OmniPluginContract mismatch.",
                "The plugin expects a different API version or metadata schema than the installed host app provides.",
                listOf(
                    FixRecommendation("Update plugin and host", "Ensure both OmniShizuku and the companion plugin are updated to compatible versions.", FixSafetyLevel.SAFE_MANUAL_ACTION),
                    FixRecommendation("Inspect plugin metadata", "Check whether required plugin metadata keys are declared properly.", FixSafetyLevel.ADVANCED_TECHNICAL),
                ),
                DiagnosticConfidence.MEDIUM,
            )
            DiagnosticCategory.MISSING_COMPANION_APP -> Quad(
                "A required companion plugin APK is not installed.",
                "Modular OmniShizuku Labs tools run from standalone companion apps.",
                listOf(
                    FixRecommendation("Install companion plugin", "Open the Labs Store to download and install the required companion APK.", FixSafetyLevel.SAFE_MANUAL_ACTION),
                ),
                DiagnosticConfidence.HIGH,
            )
            DiagnosticCategory.AUDIO_DSP_ERROR -> Quad(
                "An audio effect or DSP session failed to initialize on this device.",
                "Some Android devices or Bluetooth codecs limit global AudioEffect sessions or conflict with vendor EQ apps.",
                listOf(
                    FixRecommendation("Disable conflicting EQ apps", "Temporarily turn off Dolby Atmos or vendor sound enhancers and retry.", FixSafetyLevel.SAFE_MANUAL_ACTION),
                    FixRecommendation("Verify audio compatibility", "Check SoundMaster compatibility status for your current output device.", FixSafetyLevel.INFORMATIONAL),
                ),
                DiagnosticConfidence.MEDIUM,
            )
            DiagnosticCategory.IMS_VOLTE_ERROR -> Quad(
                "Could not query or update IMS/VoLTE network settings.",
                "Carrier firmware or Android security policies often restrict hidden telephony properties.",
                listOf(
                    FixRecommendation("Verify privileged access", "Confirm Shizuku is active and authorized.", FixSafetyLevel.PERMISSION_ACTION),
                    FixRecommendation("Check device support", "Not all carriers or modems expose IMS/VoLTE overrides via shell.", FixSafetyLevel.INFORMATIONAL),
                ),
                DiagnosticConfidence.MEDIUM,
            )
            DiagnosticCategory.MOCK_LOCATION_ERROR -> Quad(
                "Mock location simulation could not start.",
                "Android requires explicitly selecting the mock location app inside Developer Options.",
                listOf(
                    FixRecommendation("Select mock location app", "Open Developer Options → Select mock location app and choose OmniShizuku or its plugin.", FixSafetyLevel.PERMISSION_ACTION),
                ),
                DiagnosticConfidence.HIGH,
            )
            DiagnosticCategory.OEM_RESTRICTION -> Quad(
                "Your device manufacturer's software restricted this operation.",
                error.deviceContext.oemHint.ifBlank { "Custom Android skins frequently restrict background execution, USB installs, or secure settings." },
                listOf(
                    FixRecommendation("Review OEM Developer Options", error.deviceContext.oemHint.ifBlank { "Check battery optimization and security restrictions in Settings." }, FixSafetyLevel.SAFE_MANUAL_ACTION),
                ),
                DiagnosticConfidence.MEDIUM,
            )
            else -> Quad(
                "The operation failed with an unexpected error.",
                "No exact offline rule matched this error message yet. Technical details are preserved below.",
                listOf(
                    FixRecommendation("Retry operation", "Check permissions and connectivity, then retry.", FixSafetyLevel.RETRY_OPERATION),
                    FixRecommendation("Run AI Analysis", "If an AI provider is configured and cloud consent is enabled, request an AI explanation for deeper troubleshooting.", FixSafetyLevel.INFORMATIONAL),
                ),
                DiagnosticConfidence.LOW,
            )
        }
        return DiagnosticExplanation(
            source = "Local Diagnostics (Offline)",
            simpleExplanation = what,
            whyItHappened = why,
            recommendations = fixes,
            confidence = confidence,
            isAiGenerated = false,
        )
    }

    private data class Quad(
        val what: String,
        val why: String,
        val fixes: List<FixRecommendation>,
        val confidence: DiagnosticConfidence,
    )
}

object LocalDiagnosticEngine {
    fun diagnose(error: StructuredError): DiagnosticExplanation = ErrorKnowledgeBase.lookup(error)
}

object FixRecommendationEngine {
    fun sortBySafety(recommendations: List<FixRecommendation>): List<FixRecommendation> =
        recommendations.sortedBy { it.safetyLevel.ordinal }
}
