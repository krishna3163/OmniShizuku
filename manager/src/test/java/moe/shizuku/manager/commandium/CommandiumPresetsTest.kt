package moe.shizuku.manager.commandium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandiumPresetsTest {

    @Test
    fun providerPresetsValidateUrlsAndMatchKnownProviders() {
        val nonCustom = aiProviderPresets.filter { it.nameRes == null }
        assertTrue(nonCustom.size >= 6)
        assertTrue(nonCustom.all { it.name.isNotBlank() && urlIsValid(it.baseUrl) })

        assertTrue(LocalDeviceAiAdvisor.isLocalBaseUrl(LocalDeviceAiAdvisor.LOCAL_BASE_URL))
        assertTrue(LocalDeviceAiAdvisor.isLocalBaseUrl("http://127.0.0.1:8080/v1"))
        assertTrue(LocalDeviceAiAdvisor.isLocalBaseUrl("http://localhost:11434/v1"))
        assertFalse(LocalDeviceAiAdvisor.isLocalBaseUrl("https://api.openai.com/v1"))

        assertEquals("OpenRouter", matchPresetName("", ""))
        assertEquals("OpenAI", matchPresetName("OpenAI", "https://api.openai.com/v1"))
        assertEquals(
            "AI API (aiapi.network)",
            matchPresetName("AI API (aiapi.network)", "https://api.aiapi.network/v1"),
        )
        assertEquals("Custom", matchPresetName("MyServer", "https://example.invalid/v1"))
    }
}
