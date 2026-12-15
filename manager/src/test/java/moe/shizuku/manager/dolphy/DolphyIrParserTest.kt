package moe.shizuku.manager.dolphy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files

class DolphyIrParserTest {

    @Test
    fun parseFlipperIrFile_extractsRawButtonsAndRejectsEmpty() {
        val irFile = Files.createTempFile("samsung_", ".ir").toFile()
        val emptyFile = Files.createTempFile("empty_", ".ir").toFile()
        try {
            irFile.writeText(
                """
                Filetype: IR signals file
                Version: 1
                #
                name: Power
                type: raw
                frequency: 38000
                duty_cycle: 0.330000
                data: 4500 4500 560 1690 560 560
                #
                name: Mute
                type: raw
                frequency: 38000
                duty_cycle: 0.330000
                data: 4500 4500 560 560 560 1690
                """.trimIndent()
            )
            val parsed = DolphyPluginsRepository.parseFlipperIrFile(irFile)
            assertNotNull(parsed)
            assertEquals(2, parsed!!.buttons.size)
            assertEquals("Power", parsed.buttons[0].name)
            assertEquals(38000, parsed.buttons[0].frequencyHz)
            assertEquals(6, parsed.buttons[0].pattern.size)

            emptyFile.writeText("Filetype: IR signals file\n")
            assertNull(DolphyPluginsRepository.parseFlipperIrFile(emptyFile))
        } finally {
            irFile.delete()
            emptyFile.delete()
        }
    }
}
