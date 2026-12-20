package moe.shizuku.manager.agy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgyCliEngineTest {

    private val defaultEmptyMsg = "Command completed with no output."

    // ---------------------------------------------------------------------
    // selectApiKey(repoKey, fallbackKey)
    // ---------------------------------------------------------------------

    @Test
    fun selectApiKey_prefersNonBlankRepoKey() {
        val result = AgyCliEngine.selectApiKey("repo-key-123", "fallback-key-456")
        assertEquals("repo-key-123", result)
    }

    @Test
    fun selectApiKey_trimsRepoKey() {
        val result = AgyCliEngine.selectApiKey("   repo-key-123   ", "fallback-key-456")
        assertEquals("repo-key-123", result)
    }

    @Test
    fun selectApiKey_fallsBackWhenRepoKeyIsBlank() {
        val result = AgyCliEngine.selectApiKey("    ", "fallback-key-456")
        assertEquals("fallback-key-456", result)
    }

    @Test
    fun selectApiKey_fallsBackWhenRepoKeyIsNull() {
        val result = AgyCliEngine.selectApiKey(null, "fallback-key-456")
        assertEquals("fallback-key-456", result)
    }

    @Test
    fun selectApiKey_trimsFallbackKey() {
        val result = AgyCliEngine.selectApiKey("", "   fallback-key-456   ")
        assertEquals("fallback-key-456", result)
    }

    @Test
    fun selectApiKey_fallsBackWhenRepoKeyIsOnlyWhitespace() {
        val result = AgyCliEngine.selectApiKey("\t\n  ", " fallback ")
        assertEquals("fallback", result)
    }

    @Test
    fun selectApiKey_returnsEmptyWhenBothAreBlank() {
        val result = AgyCliEngine.selectApiKey("   ", "   ")
        assertTrue(result.isEmpty())
    }

    // ---------------------------------------------------------------------
    // isNoLogcatOutput(output, emptyOutputMsg)
    // ---------------------------------------------------------------------

    @Test
    fun isNoLogcatOutput_trueForEmptyString() {
        assertTrue(AgyCliEngine.isNoLogcatOutput("", defaultEmptyMsg))
    }

    @Test
    fun isNoLogcatOutput_trueForWhitespaceOnly() {
        assertTrue(AgyCliEngine.isNoLogcatOutput("   \n\t  ", defaultEmptyMsg))
    }

    @Test
    fun isNoLogcatOutput_trueForProvidedEmptyOutputMessage() {
        assertTrue(AgyCliEngine.isNoLogcatOutput("Custom empty message", "Custom empty message"))
    }

    @Test
    fun isNoLogcatOutput_trueForDefaultEmptyOutputPhrase() {
        assertTrue(
            AgyCliEngine.isNoLogcatOutput(
                "Command completed with no output.",
                "A completely different empty-output message"
            )
        )
    }

    @Test
    fun isNoLogcatOutput_trueForShizukuNotRunningMarker() {
        assertTrue(
            AgyCliEngine.isNoLogcatOutput(
                "[E] Shizuku service is not running",
                defaultEmptyMsg
            )
        )
    }

    @Test
    fun isNoLogcatOutput_trueForExecutionFailedMarker() {
        assertTrue(
            AgyCliEngine.isNoLogcatOutput(
                "[E] Execution failed: permission denied",
                defaultEmptyMsg
            )
        )
    }

    @Test
    fun isNoLogcatOutput_trueForPrivilegedServiceNotRunningMarker() {
        assertTrue(
            AgyCliEngine.isNoLogcatOutput(
                "Error: Privileged OmniShizuku Service is not running. Please start the service first.",
                defaultEmptyMsg
            )
        )
    }

    @Test
    fun isNoLogcatOutput_falseForRealExceptionLog() {
        val log = buildString {
            appendLine("E/AndroidRuntime: FATAL EXCEPTION: main")
            appendLine("Process: com.example.app, PID: 1234")
            appendLine("java.lang.IllegalStateException: Something went wrong")
            append("    at com.example.app.MainActivity.onCreate(MainActivity.kt:42)")
        }
        assertFalse(AgyCliEngine.isNoLogcatOutput(log, defaultEmptyMsg))
    }

    @Test
    fun isNoLogcatOutput_falseForNonEmptyErrorLog() {
        val log = "E/ActivityManager: ANR in com.example.app (PID 4321)"
        assertFalse(AgyCliEngine.isNoLogcatOutput(log, defaultEmptyMsg))
    }

    // ---------------------------------------------------------------------
    // extractCommands(text)
    // ---------------------------------------------------------------------

    @Test
    fun extractCommands_parsesBashFencedBlock() {
        val text = """
            Here is the recommended fix:
            ```bash
            pm grant com.example.app android.permission.CAMERA
            settings put global window_animation_scale 0
            ```
        """.trimIndent()

        val commands = AgyCliEngine.extractCommands(text)

        assertTrue(commands.contains("pm grant com.example.app android.permission.CAMERA"))
        assertTrue(commands.contains("settings put global window_animation_scale 0"))
    }

    @Test
    fun extractCommands_parsesShFencedBlock() {
        val text = "```sh\nam force-stop com.example.app\n```"

        val commands = AgyCliEngine.extractCommands(text)

        assertEquals(listOf("am force-stop com.example.app"), commands)
    }

    @Test
    fun extractCommands_parsesMultipleFencedBlocks() {
        val text = buildString {
            appendLine("```bash")
            appendLine("pm grant com.example.app android.permission.CAMERA")
            appendLine("```")
            appendLine("Some explanation in between.")
            appendLine("```sh")
            appendLine("am force-stop com.example.app")
            appendLine("```")
        }

        val commands = AgyCliEngine.extractCommands(text)

        assertTrue(commands.contains("pm grant com.example.app android.permission.CAMERA"))
        assertTrue(commands.contains("am force-stop com.example.app"))
    }

    @Test
    fun extractCommands_stripsPromptPrefixes() {
        val text = "```bash\n\$ pm clear com.example.app\n\$ settings put global window_animation_scale 0\n```"

        val commands = AgyCliEngine.extractCommands(text)

        assertTrue(commands.contains("pm clear com.example.app"))
        assertTrue(commands.contains("settings put global window_animation_scale 0"))
        assertFalse(commands.any { it.trim().startsWith("\$") })
    }

    @Test
    fun extractCommands_ignoresCommentLines() {
        val text = "```bash\n# grant the camera permission\npm grant com.example.app android.permission.CAMERA\n```"

        val commands = AgyCliEngine.extractCommands(text)

        assertTrue(commands.contains("pm grant com.example.app android.permission.CAMERA"))
        assertFalse(commands.any { it.trim().startsWith("#") })
    }

    @Test
    fun extractCommands_blocksDestructiveRmRfRoot() {
        val text = "```bash\nrm -rf /\npm grant com.example.app android.permission.CAMERA\n```"

        val commands = AgyCliEngine.extractCommands(text)

        assertFalse(commands.any { it.trim().startsWith("rm -rf /") })
        assertTrue(commands.contains("pm grant com.example.app android.permission.CAMERA"))
    }

    @Test
    fun extractCommands_returnsEmptyWhenOnlyDestructiveCommandPresent() {
        val text = "```bash\nrm -rf /\n```"

        val commands = AgyCliEngine.extractCommands(text)

        assertFalse(commands.any { it.contains("rm -rf /") })
    }

    @Test
    fun extractCommands_returnsEmptyWhenNoFencedBlockPresent() {
        val text = "The device looks healthy. No shell commands are required."

        val commands = AgyCliEngine.extractCommands(text)

        assertTrue(commands.isEmpty())
    }

    @Test
    fun extractCommands_returnsEmptyForEmptyInput() {
        assertTrue(AgyCliEngine.extractCommands("").isEmpty())
    }

    // ---------------------------------------------------------------------
    // isAgyCommand(command)
    // ---------------------------------------------------------------------

    @Test
    fun isAgyCommand_matchesAgyAndGeminiCommands() {
        assertTrue(AgyCliEngine.isAgyCommand("agy"))
        assertTrue(AgyCliEngine.isAgyCommand("  AGY fix  "))
        assertTrue(AgyCliEngine.isAgyCommand("gemini list packages"))
        assertFalse(AgyCliEngine.isAgyCommand("pm list packages"))
        assertFalse(AgyCliEngine.isAgyCommand("agylex"))
    }
}
