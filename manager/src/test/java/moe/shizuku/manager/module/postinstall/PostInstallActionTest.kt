package moe.shizuku.manager.module.postinstall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostInstallActionTest {

    @Test
    fun notInstalled_resolvesToInstall() {
        val action = PostInstallActionResolver.resolve(StoreInstallationState.NotInstalled)
        assertEquals(PostInstallActionType.INSTALL, action.type)
        assertEquals("Install", action.label)
        assertTrue(action.enabled)
    }

    @Test
    fun installing_disablesDuplicateClicksAndShowsProgress() {
        val indeterminate = PostInstallActionResolver.resolve(StoreInstallationState.Installing("Installing..."))
        assertEquals(PostInstallActionType.INSTALLING, indeterminate.type)
        assertFalse(indeterminate.enabled)

        val determinate = PostInstallActionResolver.resolve(StoreInstallationState.Installing("Downloading", 0.42f))
        assertEquals("Downloading 42%", determinate.label)
        assertFalse(determinate.enabled)
    }

    @Test
    fun installedLaunchable_resolvesToOpen() {
        val action = PostInstallActionResolver.resolve(
            StoreInstallationState.InstalledLaunchable("com.example.app", "1.2.3"),
        )
        assertEquals(PostInstallActionType.OPEN, action.type)
        assertEquals("Open", action.label)
        assertEquals("com.example.app", action.targetPackage)
    }

    @Test
    fun installedNonLaunchable_resolvesToAppInfoNotOpen() {
        val action = PostInstallActionResolver.resolve(
            StoreInstallationState.InstalledNonLaunchable("com.example.service", "2.0"),
        )
        assertEquals(PostInstallActionType.APP_INFO, action.type)
        assertEquals("App Info", action.label)
    }

    @Test
    fun installedModule_handlesRebootAndManage() {
        val reboot = PostInstallActionResolver.resolve(
            StoreInstallationState.InstalledModule("mod_a", StorePackageType.MAGISK_MODULE, requiresReboot = true),
        )
        assertEquals(PostInstallActionType.REBOOT_REQUIRED, reboot.type)

        val plugin = PostInstallActionResolver.resolve(
            StoreInstallationState.InstalledModule("plugin_a", StorePackageType.AX_PLUGIN_INTERNAL),
        )
        assertEquals(PostInstallActionType.MANAGE, plugin.type)
    }

    @Test
    fun failed_resolvesToRetry() {
        val action = PostInstallActionResolver.resolve(StoreInstallationState.Failed("network error"))
        assertEquals(PostInstallActionType.RETRY, action.type)
        assertEquals("Retry", action.label)
        assertTrue(action.enabled)
    }
}
