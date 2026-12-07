package com.droid.dolphy.plugin.store

import org.junit.Assert.assertEquals
import org.junit.Test

class PluginStoreTest {

    private val defaultSource = StoreSource(
        id = "official",
        label = "Dolphy Plugins",
        indexUrl = "https://raw.githubusercontent.com/krishna3163/Dolphy-app-Plugins/HEAD/index.json",
        builtIn = true,
    )

    @Test
    fun resolveDownloadUrl_rewritesLegacyUnvoidddUrlToKrishnaRepo() {
        val legacyUrl =
            "https://raw.githubusercontent.com/unvoiddd/Dolphy-app-Plugins/main/plugins/anti_device_detector/anti_device_detector.dolphyplugin"

        val resolved = PluginStoreRepository.resolveDownloadUrl(
            source = defaultSource,
            file = "plugins/anti_device_detector/anti_device_detector.dolphyplugin",
            rawDownload = legacyUrl,
        )

        assertEquals(
            "https://raw.githubusercontent.com/krishna3163/Dolphy-app-Plugins/HEAD/plugins/anti_device_detector/anti_device_detector.dolphyplugin",
            resolved,
        )
    }

    @Test
    fun resolveDownloadUrl_rewritesLegacyUrlWithoutFilePathUsingOwnerSwap() {
        val legacyUrl =
            "https://raw.githubusercontent.com/unvoiddd/Dolphy-app-Plugins/main/plugins/demo/demo.dolphyplugin"

        val resolved = PluginStoreRepository.resolveDownloadUrl(
            source = defaultSource,
            file = "",
            rawDownload = legacyUrl,
        )

        assertEquals(
            "https://raw.githubusercontent.com/krishna3163/Dolphy-app-Plugins/main/plugins/demo/demo.dolphyplugin",
            resolved,
        )
    }

    @Test
    fun resolveDownloadUrl_fallsBackToSourceRawUrlWhenDownloadUrlBlank() {
        val resolved = PluginStoreRepository.resolveDownloadUrl(
            source = defaultSource,
            file = "plugins/example/example.dolphyplugin",
            rawDownload = "   ",
        )

        assertEquals(
            "https://raw.githubusercontent.com/krishna3163/Dolphy-app-Plugins/HEAD/plugins/example/example.dolphyplugin",
            resolved,
        )
    }

    @Test
    fun resolveDownloadUrl_preservesCustomValidUrl() {
        val customUrl = "https://example.com/custom/plugin.dolphyplugin"

        val resolved = PluginStoreRepository.resolveDownloadUrl(
            source = defaultSource,
            file = "plugins/custom/plugin.dolphyplugin",
            rawDownload = customUrl,
        )

        assertEquals(customUrl, resolved)
    }
}
