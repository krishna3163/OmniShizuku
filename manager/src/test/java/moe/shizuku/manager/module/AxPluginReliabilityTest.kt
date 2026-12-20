package moe.shizuku.manager.module

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AxPluginReliabilityTest {

    @Test
    fun validateProcessTargetRejectsNullEmptyWhitespaceAndMultiplePids() {
        assertTrue(AxPluginReliability.validateProcessTarget(null) is ProcessValidationResult.Invalid)
        assertTrue(AxPluginReliability.validateProcessTarget("") is ProcessValidationResult.Invalid)
        assertTrue(AxPluginReliability.validateProcessTarget("   \t\n") is ProcessValidationResult.Invalid)
        assertTrue(AxPluginReliability.validateProcessTarget("1234 5678") is ProcessValidationResult.Invalid)

        val valid = AxPluginReliability.validateProcessTarget("com.google.android.gms")
        assertTrue(valid is ProcessValidationResult.Valid)
        assertEquals("com.google.android.gms", (valid as ProcessValidationResult.Valid).target)

        val validPid = AxPluginReliability.validateProcessTarget("4321")
        assertTrue(validPid is ProcessValidationResult.Valid)
        assertTrue(AxPluginReliability.isNumericPid("4321"))
        assertFalse(AxPluginReliability.isNumericPid("0"))
        assertFalse(AxPluginReliability.isNumericPid("gms"))
    }

    @Test
    fun validateTargetSdkVersionRejectsMissingMalformedAndOutOfRangeValues() {
        assertTrue(AxPluginReliability.validateTargetSdkVersion(null) is TargetSdkValidationResult.Invalid)
        assertTrue(AxPluginReliability.validateTargetSdkVersion("") is TargetSdkValidationResult.Invalid)
        assertTrue(AxPluginReliability.validateTargetSdkVersion("  ") is TargetSdkValidationResult.Invalid)
        assertTrue(AxPluginReliability.validateTargetSdkVersion("abc") is TargetSdkValidationResult.Invalid)
        assertTrue(AxPluginReliability.validateTargetSdkVersion("0") is TargetSdkValidationResult.Invalid)
        assertTrue(AxPluginReliability.validateTargetSdkVersion("-1") is TargetSdkValidationResult.Invalid)
        assertTrue(AxPluginReliability.validateTargetSdkVersion("100") is TargetSdkValidationResult.Invalid)

        val api37 = AxPluginReliability.validateTargetSdkVersion("37")
        assertTrue(api37 is TargetSdkValidationResult.Valid)
        assertEquals(37, (api37 as TargetSdkValidationResult.Valid).apiLevel)
    }

    @Test
    fun classifyDeviceConfigOutputHandlesAllowlistPermissionUnsupportedSuccessAndFailure() {
        val allowlistErr = """
            java.lang.SecurityException: Permission denial for flag 'activity_manager/fgs_start_allowed_log_sample_rate'; allowlist permission granted, but must add flag to the allowlist
        """.trimIndent()
        assertEquals(
            DeviceConfigResult.SKIPPED_PERMISSION,
            AxPluginReliability.classifyDeviceConfigOutput(255, allowlistErr)
        )
        assertEquals(
            DeviceConfigResult.SKIPPED_PERMISSION,
            AxPluginReliability.classifyDeviceConfigOutput(1, "SecurityException: Permission denial")
        )
        assertEquals(
            DeviceConfigResult.SKIPPED_UNSUPPORTED,
            AxPluginReliability.classifyDeviceConfigOutput(1, "Unknown namespace: runtime_native_boot")
        )
        assertEquals(
            DeviceConfigResult.SKIPPED_UNSUPPORTED,
            AxPluginReliability.classifyDeviceConfigOutput(1, "cmd: Can't find service: device_config")
        )
        assertEquals(
            DeviceConfigResult.SUCCESS,
            AxPluginReliability.classifyDeviceConfigOutput(0, "")
        )
        assertEquals(
            DeviceConfigResult.FAILED,
            AxPluginReliability.classifyDeviceConfigOutput(1, "Unexpected runtime failure")
        )
    }

    @Test
    fun analyzeOutputDetectsAllReportedExSimpleAndAndroid17Errors() {
        val stderr = """
            java.lang.SecurityException: Permission denial for flag 'activity_manager/fgs_start_allowed_log_sample_rate'; allowlist permission granted, but must add flag to the allowlist
            java.lang.SecurityException: Permission denial for flag 'settings_ui/event_logging_enabled'; allowlist permission granted, but must add flag to the allowlist
            cmd: Can't find service: ufw
            cmd: Can't find service: tare
            IllegalArgumentException: Unknown process: 
            Error: could not find process: com.google.android.gms
            Invalid targetSdkVersion!
            SDK sandbox state cannot be changed (permanently disabled).
        """.trimIndent()

        val summary = AxPluginReliability.analyzeOutput(
            exitCode = 1,
            stdout = "[AX_RESULT] SUCCESS activity_manager/max_cached_processes|Applied",
            stderr = stderr,
            androidApiLevel = 37
        )

        assertEquals(AxPluginExecutionStatus.PARTIAL_SUCCESS, summary.status)
        assertEquals(1, summary.succeededCount)
        assertEquals(7, summary.skippedCount)
        assertEquals(1, summary.failedCount)
        assertEquals(37, summary.androidApiLevel)

        val categories = summary.issues.map { it.category }.toSet()
        assertTrue(AxPluginIssueCategory.DEVICE_CONFIG_ALLOWLIST in categories)
        assertTrue(AxPluginIssueCategory.MISSING_SERVICE in categories)
        assertTrue(AxPluginIssueCategory.EMPTY_PROCESS_NAME in categories)
        assertTrue(AxPluginIssueCategory.MISSING_PROCESS in categories)
        assertTrue(AxPluginIssueCategory.INVALID_TARGET_SDK in categories)
        assertTrue(AxPluginIssueCategory.SDK_SANDBOX_IMMUTABLE in categories)
    }

    @Test
    fun analyzeOutputDistinguishesSuccessSkippedFailedTimeoutAndCancelled() {
        val ok = AxPluginReliability.analyzeOutput(exitCode = 0, stdout = "done", stderr = "", androidApiLevel = 34)
        assertEquals(AxPluginExecutionStatus.SUCCESS, ok.status)
        assertEquals(1, ok.succeededCount)
        assertEquals(0, ok.failedCount)

        val skippedOnly = AxPluginReliability.analyzeOutput(
            exitCode = 0,
            stdout = "[AX_RESULT] SKIPPED_UNSUPPORTED ufw|Service 'ufw' unavailable",
            stderr = "",
            androidApiLevel = 35
        )
        assertEquals(AxPluginExecutionStatus.SKIPPED, skippedOnly.status)
        assertEquals(0, skippedOnly.succeededCount)
        assertEquals(1, skippedOnly.skippedCount)

        val failed = AxPluginReliability.analyzeOutput(exitCode = 1, stdout = "", stderr = "boom", androidApiLevel = 36)
        assertEquals(AxPluginExecutionStatus.FAILED, failed.status)
        assertEquals(1, failed.failedCount)

        val timeout = AxPluginReliability.analyzeOutput(
            exitCode = AxBridgeProtocol.EXIT_TIMEOUT,
            stdout = "",
            stderr = "",
            timedOut = true,
            androidApiLevel = 37
        )
        assertEquals(AxPluginExecutionStatus.TIMEOUT, timeout.status)
        assertTrue(timeout.issues.any { it.category == AxPluginIssueCategory.TIMEOUT })

        val cancelled = AxPluginReliability.analyzeOutput(
            exitCode = 130,
            stdout = "",
            stderr = "",
            cancelled = true,
            androidApiLevel = 37
        )
        assertEquals(AxPluginExecutionStatus.CANCELLED, cancelled.status)
        assertTrue(cancelled.issues.any { it.category == AxPluginIssueCategory.CANCELLED })
    }

    @Test
    fun analyzeOutputDeduplicatesRepeatedAllowlistErrors() {
        val repeated = """
            java.lang.SecurityException: Permission denial for flag 'activity_manager/fgs_atom_sample_rate'; allowlist permission granted, but must add flag to the allowlist
            java.lang.SecurityException: Permission denial for flag 'activity_manager/fgs_atom_sample_rate'; allowlist permission granted, but must add flag to the allowlist
        """.trimIndent()
        val summary = AxPluginReliability.analyzeOutput(exitCode = 0, stdout = "", stderr = repeated)
        assertEquals(1, summary.issues.size)
        assertEquals("activity_manager/fgs_atom_sample_rate", summary.issues.first().target)
    }

    @Test
    fun redactSensitiveLogMasksTokensAndPasswords() {
        val raw = "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abc token=secret123 password=myPass api_key:key999"
        val redacted = AxPluginReliability.redactSensitiveLog(raw)
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(redacted.contains("secret123"))
        assertFalse(redacted.contains("myPass"))
        assertFalse(redacted.contains("key999"))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun shellCompatHelperPreludeDefinesRequiredSafetyFunctions() {
        val prelude = AxPluginReliability.SHELL_COMPAT_HELPER_PRELUDE
        assertTrue(prelude.contains("ax_has_service()"))
        assertTrue(prelude.contains("ax_device_config_put()"))
        assertTrue(prelude.contains("ax_device_config_delete()"))
        assertTrue(prelude.contains("ax_safe_pidof()"))
        assertTrue(prelude.contains("ax_safe_trim_memory()"))
        assertTrue(prelude.contains("ax_safe_compat_disable_all()"))
        assertTrue(prelude.contains("ax_safe_sdk_sandbox_reset()"))
        assertTrue(prelude.contains("ax_safe_cmd_service()"))
        assertTrue(prelude.contains("trap ax_cleanup EXIT INT TERM"))
    }
}
