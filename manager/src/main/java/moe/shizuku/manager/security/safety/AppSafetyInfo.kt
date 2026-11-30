package moe.shizuku.manager.security.safety

/** Result of one safety check; drives the row UI without leaking network details. */
sealed interface SafetyCheckStatus {
    data object Loading : SafetyCheckStatus
    /** No API key configured — check intentionally skipped. */
    data object KeyRequired : SafetyCheckStatus
    data class Done(
        val headline: String,
        val supporting: String? = null,
        val positive: Boolean = true,
    ) : SafetyCheckStatus
    data class Failed(val message: String) : SafetyCheckStatus
}

data class AppSafetyInfo(
    val installerSource: String? = null,
    val certSha256: String? = null,
    val apkSha256: String? = null,
    val virusTotal: SafetyCheckStatus = SafetyCheckStatus.KeyRequired,
    val pithus: SafetyCheckStatus = SafetyCheckStatus.KeyRequired,
)
