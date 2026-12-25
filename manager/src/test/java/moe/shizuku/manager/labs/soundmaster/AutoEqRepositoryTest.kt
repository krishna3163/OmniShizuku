package moe.shizuku.manager.labs.soundmaster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoEqRepositoryTest {

    @Test
    fun `parseIndexMarkdown parses entries including parentheses in model paths`() {
        val sample = """
            # Index
            - [1Custom SA02](./crinacle/711%20in-ear/1Custom%20SA02) by crinacle on 711
            - [1MORE Aero (ANC Off)](./HypetheSonics/GRAS%20RA0045%20in-ear/1MORE%20Aero%20(ANC%20Off)) by HypetheSonics on GRAS RA0045
            - [Sony WH-1000XM5 (ANC On)](./oratory1990/over-ear/Sony%20WH-1000XM5%20(ANC%20On)) by oratory1990
        """.trimIndent()

        val parsed = AutoEqRepository.parseIndexMarkdown(sample)
        assertEquals(3, parsed.size)
        assertEquals("1MORE Aero (ANC Off)", parsed[1].name)
        assertEquals("HypetheSonics/GRAS RA0045 in-ear/1MORE Aero (ANC Off)", parsed[1].relativeDir)
        assertTrue(parsed[2].source.contains("oratory1990"))
    }
}
