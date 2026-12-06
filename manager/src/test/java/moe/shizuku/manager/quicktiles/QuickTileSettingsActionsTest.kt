package moe.shizuku.manager.quicktiles

import moe.shizuku.manager.utils.DnsHostnameValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class QuickTileSettingsActionsTest {

    @Test
    fun legacyRbnAndOmniShizukuActionNamesAreDistinctAndComplete() {
        val legacyActions = listOf(
            ShortcutActionActivity.ACTION_DNS_OFF,
            ShortcutActionActivity.ACTION_DNS_AUTO,
            ShortcutActionActivity.ACTION_DNS_CLOUDFLARE,
            ShortcutActionActivity.ACTION_DNS_ADGUARD,
            ShortcutActionActivity.ACTION_DNS_QUAD9,
            ShortcutActionActivity.ACTION_USB_ON,
            ShortcutActionActivity.ACTION_USB_OFF,
        )
        val omniActions = listOf(
            ShortcutActionActivity.ACTION_OMNI_DNS_OFF,
            ShortcutActionActivity.ACTION_OMNI_DNS_AUTO,
            ShortcutActionActivity.ACTION_OMNI_DNS_CLOUDFLARE,
            ShortcutActionActivity.ACTION_OMNI_DNS_ADGUARD,
            ShortcutActionActivity.ACTION_OMNI_DNS_QUAD9,
            ShortcutActionActivity.ACTION_OMNI_USB_ON,
            ShortcutActionActivity.ACTION_OMNI_USB_OFF,
        )
        assertEquals(7, legacyActions.toSet().size)
        assertEquals(7, omniActions.toSet().size)
        assertEquals(14, (legacyActions + omniActions).toSet().size)
    }

    @Test
    fun quickTileDnsPresetHostnamesNormalizeCleanly() {
        assertNotNull(DnsHostnameValidator.normalize(QuickTileSettingsManager.HOSTNAME_CLOUDFLARE))
        assertNotNull(DnsHostnameValidator.normalize(QuickTileSettingsManager.HOSTNAME_ADGUARD))
        assertNotNull(DnsHostnameValidator.normalize(QuickTileSettingsManager.HOSTNAME_QUAD9))
    }
}
