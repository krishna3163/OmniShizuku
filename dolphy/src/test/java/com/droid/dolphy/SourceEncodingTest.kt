package com.droid.dolphy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

class SourceEncodingTest {

    private fun findDir(relative: String): File {
        val candidates = listOf(File(relative), File("app/$relative"))
        return candidates.first { it.isDirectory }
    }

    private fun decodeStrict(bytes: ByteArray): String? {
        return try {
            val decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            null
        }
    }

    @Test
    fun `all Kotlin sources are valid UTF-8`() {
        val root = findDir("src/main/java")
        val bad = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { decodeStrict(it.readBytes()) == null }
            .map { it.path }
            .toList()
        assertEquals("Non UTF-8 Kotlin sources: $bad", emptyList<String>(), bad)
    }

    @Test
    fun `all string resource files are valid UTF-8 without replacement chars`() {
        val res = findDir("src/main/res")
        val files = res.listFiles().orEmpty()
            .filter { it.isDirectory && it.name.startsWith("values") }
            .flatMap { it.listFiles().orEmpty().toList() }
            .filter { it.isFile && it.name.endsWith(".xml") }
        assertTrue("No resource files found", files.isNotEmpty())
        files.forEach { file ->
            val text = decodeStrict(file.readBytes())
            assertTrue("${file.path} is not valid UTF-8", text != null)
            assertFalse("${file.path} contains U+FFFD", text!!.contains('\uFFFD'))
        }
    }

    @Test
    fun `no Kotlin source contains a replacement character`() {
        val root = findDir("src/main/java")
        val bad = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { decodeStrict(it.readBytes())?.contains('\uFFFD') == true }
            .map { it.path }
            .toList()
        assertEquals("Files with U+FFFD: $bad", emptyList<String>(), bad)
    }

    @Test
    fun `ir widget jammer category and cyrillic normalisation are intact`() {
        assertEquals("ИК глушилка", IR_JAMMER_CATEGORY)
        assertEquals("ик глушилка", IrWidgetRuntime.normalizeSearch(IR_JAMMER_CATEGORY))
        assertEquals("vol", IrWidgetRuntime.normalizeSearch("Vol+"))
        assertEquals("power", IrWidgetRuntime.normalizeSearch("Power"))
    }
}
